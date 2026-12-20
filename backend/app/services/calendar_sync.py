"""
app/services/calendar_sync.py — Google Calendar sync service.

Responsibilities:
  1. Decrypt the user's stored Google refresh token.
  2. Exchange it for a live access token via Google's OAuth2 flow.
  3. Fetch upcoming events from the Google Calendar API.
  4. Geocode event addresses into lat/lng coordinates.
  5. Upsert events into the calendar_events table in Supabase.
"""

from datetime import datetime, timezone, timedelta

import httpx
from google.auth.exceptions import RefreshError
from google.oauth2.credentials import Credentials
from googleapiclient.errors import HttpError
from googleapiclient.discovery import build

from app.core.config import Settings
from app.core.database import get_service_client
from app.core.security import TokenUnreadable, decrypt_token


SYNC_DAYS = 14  # how many days ahead to import



class CalendarAccessError(Exception):
    """Google Calendar cannot be read: code is not_connected, token_unreadable, access_denied
    or access_revoked. `detail` carries the underlying reason for the log (never for the API
    response, which keeps its shape)."""

    def __init__(self, code: str, detail: str | None = None):
        super().__init__(code if detail is None else f"{code}: {detail}")
        self.code = code
        self.detail = detail


class CalendarSyncService:
    def __init__(self, settings: Settings):
        self.settings = settings
        self.db = get_service_client()

    # ── Public Methods ─────────────────────────────────────────────────────

    async def sync_user_events(self, user_id: str) -> int:
        """
        Full sync pipeline for a single user:
        decrypt token → fetch Google events → geocode → upsert to DB.
        Returns the number of events synced.
        """
        # 1. Get the encrypted token from the database
        result = (
            self.db.table("users")
            .select("google_cal_token")
            .eq("id", user_id)
            .execute()
        )
        if not result.data or not result.data[0].get("google_cal_token"):
            reason = "no users row for this id" if not result.data else "google_cal_token is empty"
            raise CalendarAccessError("not_connected", reason)

        encrypted_token = result.data[0]["google_cal_token"]

        # 2. Decrypt the refresh token
        try:
            refresh_token = decrypt_token(encrypted_token, self.settings)
        except TokenUnreadable as exc:
            # The stored token cannot be decrypted (ENCRYPTION_KEY differs from the one it was
            # encrypted with, or the stored value is damaged), so it can never be used again.
            # Keeping it would fail every sync forever on a token nobody can read, so it is
            # discarded and the connection is reported as missing: the app answers that with a
            # Reconnect button, which is the one action that can actually fix it.
            self._discard_token(user_id)
            raise CalendarAccessError(
                "not_connected", f"stored token unreadable ({exc}); discarded it"
            )

        # 3. Build Google credentials and fetch events
        credentials = Credentials(
            token=None,
            refresh_token=refresh_token,
            client_id=self.settings.google_client_id,
            client_secret=self.settings.google_client_secret,
            token_uri="https://oauth2.googleapis.com/token",
        )

        service = build("calendar", "v3", credentials=credentials)

        now = datetime.now(timezone.utc)
        start_of_day = now.replace(hour=0, minute=0, second=0, microsecond=0)
        end_of_day = start_of_day + timedelta(days=SYNC_DAYS)
        time_min = start_of_day.isoformat()
        time_max = end_of_day.isoformat()

        gcal_events = []
        page_token = None
        while True:
            try:
                events_result = (
                    service.events()
                    .list(
                        calendarId="primary",
                        timeMin=time_min,
                        timeMax=time_max,
                        singleEvents=True,
                        orderBy="startTime",
                        maxResults=250,
                        pageToken=page_token,
                    )
                    .execute()
                )
            except RefreshError as exc:
                # Google rejected the refresh token itself: revoked, expired, or invalidated.
                raise CalendarAccessError("access_revoked", f"{type(exc).__name__}: {exc}")
            except HttpError as exc:
                # Google granular consent lets users sign in without ticking the Calendar box.
                if exc.resp.status in (401, 403):
                    raise CalendarAccessError(
                        "access_denied", f"events.list HTTP {exc.resp.status}: {exc}"
                    )
                raise
            gcal_events.extend(events_result.get("items", []))
            page_token = events_result.get("nextPageToken")
            if not page_token:
                break

        # Existing rows: lets us keep user-assigned places and skip re-geocoding.
        prior = (
            self.db.table("calendar_events")
            .select("gcal_event_id, location_name, lat, lng, location_source")
            .eq("user_id", user_id).gte("start_time", time_min).lt("start_time", time_max)
            .execute().data
        )
        self._prior = {r["gcal_event_id"]: r for r in prior}

        # Places the user assigned by hand, newest first, keyed by normalized title.
        # A freshly synced instance of a recurring event (no location text in the
        # calendar) inherits the place the user already set for the same title.
        assigned = (
            self.db.table("calendar_events")
            .select("title, place_id, location_name, lat, lng")
            .eq("user_id", user_id).eq("location_source", "user")
            .not_.is_("lat", "null")
            .order("start_time", desc=True).limit(500)
            .execute().data
        )
        self._title_place = {}
        for r in assigned:
            key = (r.get("title") or "").strip().lower()
            if key and key not in self._title_place:
                self._title_place[key] = r

        # Geocodes are memoized per address: 14 instances of a daily class at the
        # same address cost one lookup (and one rate-limit pause), not fourteen.
        self._geo_memo = {}

        # Events the user deleted in the app: sync must never re-add them
        # (migration 006). Best-effort: an older database just re-syncs everything.
        try:
            self._deleted_gcal = {
                r["gcal_event_id"]
                for r in self.db.table("calendar_deletions")
                .select("gcal_event_id").eq("user_id", user_id).execute().data
            }
        except Exception:
            self._deleted_gcal = set()

        # 4. Process each event: geocode and collect rows, then upsert in two calls -
        #    one for rows keeping a user-assigned place (base columns only, so the
        #    place columns survive the upsert), one for geocoded rows (uniform shape).
        #    A single mixed batch lets PostgREST null the "missing" place columns.
        base_rows = []
        geo_rows = []
        gcal_ids = set()
        for event in gcal_events:
            gcal_id = event.get("id")
            if gcal_id:
                if gcal_id in getattr(self, "_deleted_gcal", set()):
                    continue   # the user deleted this event in the app: leave it gone
                gcal_ids.add(gcal_id)
            row = await self._process_event(event, user_id)
            if row:
                if row.pop("_keep_user_place", False):
                    base_rows.append(row)
                else:
                    geo_rows.append(row)

        if base_rows:
            self.db.table("calendar_events").upsert(base_rows, on_conflict="user_id,gcal_event_id").execute()
        if geo_rows:
            self.db.table("calendar_events").upsert(geo_rows, on_conflict="user_id,gcal_event_id").execute()

        # 5. Delete events from DB that no longer exist in Google Calendar
        #    (i.e. the user deleted or moved them out of today's window).
        #    Never mass-delete on an empty fetch: that is far more likely a failed
        #    or partial response than the user deleting every event at once.
        if not gcal_events:
            return 0
        # Only synced rows (gcal_event_id set) are stale-deletable: manual events
        # created in the app have no Google id and must survive every sync.
        existing = (
            self.db.table("calendar_events")
            .select("gcal_event_id")
            .eq("user_id", user_id)
            .not_.is_("gcal_event_id", "null")
            .gte("start_time", time_min)
            .lt("start_time", time_max)
            .execute()
        )
        stale = [r["gcal_event_id"] for r in existing.data if r["gcal_event_id"] not in gcal_ids]
        if stale:
            (
                self.db.table("calendar_events")
                .delete()
                .eq("user_id", user_id)
                .in_("gcal_event_id", stale)
                .execute()
            )

        return len(base_rows) + len(geo_rows)

    def _discard_token(self, user_id: str) -> None:
        """Drop a stored Google token that can never be decrypted again. Best effort: if the
        write fails the caller still reports the connection as missing."""
        try:
            self.db.table("users").update({"google_cal_token": None}).eq("id", user_id).execute()
        except Exception:  # noqa: BLE001 - a failed cleanup must not change the answer
            pass

    async def get_events_today(self, user_id: str, start_of_day: datetime | None = None) -> list[dict]:
        """
        Fetch today's events from the database for the given user.
        Returns them sorted by start_time.
        """
        if start_of_day is None:
            start_of_day = datetime.now(timezone.utc).replace(hour=0, minute=0, second=0, microsecond=0)
        end_of_day = start_of_day + timedelta(days=1)

        result = (
            self.db.table("calendar_events")
            .select(
                "id, title, start_time, end_time, location_name, lat, lng, "
                "category_id, block_id, place_id, location_source, buffer_override_minutes, "
                "travel_mode, notif_scheduled, notif_sent, is_all_day"
            )
            .eq("user_id", user_id)
            .gte("start_time", start_of_day.isoformat())
            .lt("start_time", end_of_day.isoformat())
            .order("start_time")
            .execute()
        )
        return result.data

    # ── Private Helpers ────────────────────────────────────────────────────

    async def _process_event(self, gcal_event: dict, user_id: str) -> dict | None:
        """
        Transform a raw Google Calendar event into a database row.
        Geocodes the location if present, then upserts into calendar_events.
        """
        gcal_id = gcal_event.get("id")
        if not gcal_id:
            return None

        # Parse start/end times (handle all-day vs timed events)
        start = gcal_event.get("start", {})
        end = gcal_event.get("end", {})
        start_time = start.get("dateTime") or start.get("date")
        end_time = end.get("dateTime") or end.get("date")
        # Google sends all-day events as a bare date (start.date, no dateTime). Stored as
        # UTC midnight that renders as 05:30 in IST and looks like a timed event, so flag it:
        # all-day events never get a leave time and the app shows "All day" instead of a time.
        is_all_day = "date" in start and "dateTime" not in start

        if not start_time or not end_time:
            return None

        location_str = gcal_event.get("location", "")
        prior = getattr(self, "_prior", {}).get(gcal_id)

        # A place the user assigned in the app wins over the calendar text.
        keep_user_place = bool(prior and prior.get("location_source") in ("user", "cleared"))
        # A saved place named in the calendar location text wins over geocoding and
        # needs no geocode at all: vague locations (a hall, a block, "Room 1321")
        # often cannot be geocoded, which used to leave the event with no location
        # even though the calendar had one.
        named_place = None
        if not keep_user_place and location_str:
            named_place = self._match_place_by_name(user_id, location_str)
        if keep_user_place:
            lat = lng = None
        elif named_place is not None:
            lat, lng = named_place["lat"], named_place["lng"]
        elif prior and location_str and prior.get("location_name") == location_str \
                and prior.get("lat") is not None:
            lat, lng = prior["lat"], prior["lng"]          # unchanged: no new geocode call
        elif location_str:
            memo = getattr(self, "_geo_memo", None)
            if memo is not None and location_str in memo:
                lat, lng = memo[location_str]              # same address already looked up this run
            else:
                lat, lng = self._shared_geocode(location_str)
                if lat is None:
                    lat, lng = await self._geocode_address(location_str)
                    if lat is not None:
                        self._store_shared_geocode(location_str, lat, lng)
                if memo is not None:
                    memo[location_str] = (lat, lng)
        else:
            lat, lng = None, None

        # Snap to the user's own saved places. A pin the user placed by hand is exact;
        # a Nominatim hit for a vague calendar location is often a street or area
        # centroid tens of meters off. A place-name match in the location text wins;
        # otherwise a geocode result within _PLACE_SNAP_M of a saved place snaps to it.
        # Covers old rows too: the "unchanged" branch above reuses prior geocoded
        # coordinates, and this upgrades them to the saved pin on the next sync.
        snapped_place = named_place
        if not keep_user_place and snapped_place is None and location_str and lat is not None:
            snapped_place = self._match_place(user_id, location_str, lat, lng)
            if snapped_place is not None:
                lat, lng = snapped_place["lat"], snapped_place["lng"]

        # New or location-less instance of an event the user has already placed by
        # title (e.g. next week's class): inherit that place instead of staying blank.
        inherited = None
        if not keep_user_place and not location_str and lat is None:
            inherited = getattr(self, "_title_place", {}).get(
                (gcal_event.get("summary") or "").strip().lower()
            )

        # Build the row for upsert
        row = {
            "user_id": user_id,
            "gcal_event_id": gcal_id,
            "title": gcal_event.get("summary", ""),
            "start_time": start_time,
            "end_time": end_time,
            "is_all_day": is_all_day,
        }
        if keep_user_place:
            # Upserted separately (base columns only): PostgREST fills keys that are
            # missing in SOME rows of a batch with NULL, which would wipe the user's
            # place on every sync. Same reason geo rows below are normalized to one shape.
            row["_keep_user_place"] = True
        if not keep_user_place:
            if inherited is not None:
                row["place_id"] = inherited["place_id"]
                row["location_name"] = inherited["location_name"]
                row["lat"], row["lng"] = inherited["lat"], inherited["lng"]
                row["location_source"] = "user"
                lat, lng = inherited["lat"], inherited["lng"]
            else:
                row["location_name"] = location_str or None
                if location_str:
                    row["location_source"] = "calendar"
                if snapped_place is not None:
                    row["place_id"] = snapped_place["id"]
                if lat is not None and lng is not None:
                    row["lat"], row["lng"] = lat, lng
                elif not location_str:
                    row["lat"] = row["lng"] = None

        # Only set PostGIS point if geocoding succeeded
        if not keep_user_place and lat is not None and lng is not None:
            # PostGIS expects WKT: 'POINT(lng lat)' — note longitude first!
            row["location"] = f"POINT({lng} {lat})"

        if not keep_user_place:
            for k in ("place_id", "location_name", "lat", "lng", "location", "location_source"):
                row.setdefault(k, None)

        # No write here: the caller upserts after the loop.
        return row


    _PLACE_SNAP_M = 150.0  # max distance between a geocode hit and a saved place to snap

    @staticmethod
    def _dist_m(a_lat: float, a_lng: float, b_lat: float, b_lng: float) -> float:
        from math import asin, cos, radians, sin, sqrt
        p1, p2 = radians(a_lat), radians(b_lat)
        dp, dl = radians(b_lat - a_lat), radians(b_lng - a_lng)
        h = sin(dp / 2) ** 2 + cos(p1) * cos(p2) * sin(dl / 2) ** 2
        return 2 * 6371000 * asin(sqrt(h))

    def _user_places(self, user_id: str) -> list:
        """The user's saved places, fetched once per user per sync run. Best-effort:
        any error means no snapping this run."""
        cache = getattr(self, "_places_cache", None)
        if cache is None:
            cache = self._places_cache = {}
        if user_id not in cache:
            try:
                cache[user_id] = (
                    self.db.table("places").select("id,name,lat,lng")
                    .eq("user_id", user_id).execute().data or []
                )
            except Exception:
                cache[user_id] = []
        return cache[user_id]

    def _match_place_by_name(self, user_id: str, location_str: str) -> dict | None:
        """A saved place whose name appears in the location text (or the whole text in
        the name). No coordinates needed, so it also fires when geocoding fails."""
        places = [p for p in self._user_places(user_id)
                  if p.get("lat") is not None and p.get("lng") is not None]
        if not places:
            return None
        norm = " ".join((location_str or "").lower().split())
        for p in places:
            n = " ".join((p.get("name") or "").lower().split())
            if len(n) >= 3 and (n in norm or norm in n):
                return p
        return None

    def _match_place(self, user_id: str, location_str: str, lat: float, lng: float) -> dict | None:
        """Saved place for a calendar location: a place name inside the location text
        (nearest such place to the geocode hit), else the nearest saved place within
        _PLACE_SNAP_M of the hit."""
        named = self._match_place_by_name(user_id, location_str)
        if named is not None:
            return named
        places = [p for p in self._user_places(user_id)
                  if p.get("lat") is not None and p.get("lng") is not None]
        if not places:
            return None
        near = [p for p in places if self._dist_m(lat, lng, p["lat"], p["lng"]) <= self._PLACE_SNAP_M]
        return min(near, key=lambda p: self._dist_m(lat, lng, p["lat"], p["lng"])) if near else None

    @staticmethod
    def _geo_key(address: str) -> str:
        return " ".join((address or "").lower().split())

    def _shared_geocode(self, address: str) -> tuple[float | None, float | None]:
        """Shared cross-user geocode cache lookup (migrations/004_geocode_cache.sql).
        Best-effort: any error, including the table not existing yet, is a cache miss."""
        try:
            rows = (
                self.db.table("geocode_cache")
                .select("lat,lng")
                .eq("normalized_address", self._geo_key(address))
                .limit(1)
                .execute().data
            )
            if rows and rows[0].get("lat") is not None:
                return rows[0]["lat"], rows[0]["lng"]
        except Exception:
            pass
        return None, None

    def _store_shared_geocode(self, address: str, lat: float, lng: float) -> None:
        """Best-effort write to the shared cache; failures never break sync."""
        try:
            self.db.table("geocode_cache").upsert({
                "normalized_address": self._geo_key(address),
                "address": address,
                "lat": lat,
                "lng": lng,
            }).execute()
        except Exception:
            pass

    async def _geocode_address(self, address: str) -> tuple[float | None, float | None]:
        """
        Call the OpenStreetMap (Nominatim) Geocoding API to convert an 
        address string into (latitude, longitude). Returns (None, None) on failure.
        Nominatim is 100% free and requires no API key.
        """
        import asyncio

        url = "https://nominatim.openstreetmap.org/search"
        params = {"q": address, "format": "json", "limit": 1}
        headers = {
            # Nominatim STRICTLY requires a custom User-Agent
            "User-Agent": "Waypoint-Smart-Dispatcher/1.0"
        }

        client = getattr(self, "_geo_client", None)
        if client is None:
            client = self._geo_client = httpx.AsyncClient(timeout=15)
        try:
            resp = await client.get(url, params=params, headers=headers)
        except httpx.HTTPError:
            return None, None

        # Respect Nominatim's strict 1 request per second rate limit. Only real
        # requests pause; memoized repeats (same address, many instances) never reach here.
        await asyncio.sleep(1.1)

        if resp.status_code != 200:
            return None, None

        data = resp.json()
        if not data:
            return None, None

        # Nominatim returns lat/lon as strings
        lat = float(data[0]["lat"])
        lng = float(data[0]["lon"])
        return lat, lng

