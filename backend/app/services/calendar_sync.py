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
    """Google Calendar cannot be read: code is not_connected, access_denied or access_revoked."""

    def __init__(self, code: str):
        super().__init__(code)
        self.code = code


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
            raise CalendarAccessError("not_connected")

        encrypted_token = result.data[0]["google_cal_token"]

        # 2. Decrypt the refresh token
        try:
            refresh_token = decrypt_token(encrypted_token, self.settings)
        except TokenUnreadable:
            raise CalendarAccessError("token_unreadable")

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
                )
                .execute()
            )
        except RefreshError:
            raise CalendarAccessError("access_revoked")
        except HttpError as exc:
            # Google granular consent lets users sign in without ticking the Calendar box.
            if exc.resp.status in (401, 403):
                raise CalendarAccessError("access_denied")
            raise

        gcal_events = events_result.get("items", [])

        # Existing rows: lets us keep user-assigned places and skip re-geocoding.
        prior = (
            self.db.table("calendar_events")
            .select("gcal_event_id, location_name, lat, lng, location_source")
            .eq("user_id", user_id).gte("start_time", time_min).lt("start_time", time_max)
            .execute().data
        )
        self._prior = {r["gcal_event_id"]: r for r in prior}

        # 4. Process each event: geocode and upsert
        synced_count = 0
        gcal_ids = set()
        for event in gcal_events:
            gcal_id = event.get("id")
            if gcal_id:
                gcal_ids.add(gcal_id)
            row = await self._process_event(event, user_id)
            if row:
                synced_count += 1

        # 5. Delete events from DB that no longer exist in Google Calendar
        #    (i.e. the user deleted or moved them out of today's window)
        existing = (
            self.db.table("calendar_events")
            .select("gcal_event_id")
            .eq("user_id", user_id)
            .gte("start_time", time_min)
            .lt("start_time", time_max)
            .execute()
        )
        for row in existing.data:
            if row["gcal_event_id"] not in gcal_ids:
                (
                    self.db.table("calendar_events")
                    .delete()
                    .eq("user_id", user_id)
                    .eq("gcal_event_id", row["gcal_event_id"])
                    .execute()
                )

        return synced_count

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
                "category_id, block_id, notif_scheduled, notif_sent"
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

        if not start_time or not end_time:
            return None

        location_str = gcal_event.get("location", "")
        prior = getattr(self, "_prior", {}).get(gcal_id)

        # A place the user assigned in the app wins over the calendar text.
        keep_user_place = bool(prior and prior.get("location_source") in ("user", "cleared"))
        if keep_user_place:
            lat = lng = None
        elif prior and location_str and prior.get("location_name") == location_str \
                and prior.get("lat") is not None:
            lat, lng = prior["lat"], prior["lng"]          # unchanged: no new geocode call
        else:
            lat, lng = await self._geocode_address(location_str) if location_str else (None, None)

        # Build the row for upsert
        row = {
            "user_id": user_id,
            "gcal_event_id": gcal_id,
            "title": gcal_event.get("summary", ""),
            "start_time": start_time,
            "end_time": end_time,
        }
        if not keep_user_place:
            row["location_name"] = location_str or None
            if location_str:
                row["location_source"] = "calendar"
            if lat is not None and lng is not None:
                row["lat"], row["lng"] = lat, lng
            elif not location_str:
                row["lat"] = row["lng"] = None

        # Only set PostGIS point if geocoding succeeded
        if not keep_user_place and lat is not None and lng is not None:
            # PostGIS expects WKT: 'POINT(lng lat)' — note longitude first!
            row["location"] = f"POINT({lng} {lat})"

        # Upsert: if the gcal_event_id already exists for this user, update it.
        result = (
            self.db.table("calendar_events")
            .upsert(row, on_conflict="user_id,gcal_event_id")
            .execute()
        )

        return result.data[0] if result.data else None

    async def _geocode_address(self, address: str) -> tuple[float | None, float | None]:
        """
        Call the OpenStreetMap (Nominatim) Geocoding API to convert an 
        address string into (latitude, longitude). Returns (None, None) on failure.
        Nominatim is 100% free and requires no API key.
        """
        import urllib.parse
        import asyncio

        encoded_address = urllib.parse.quote(address)
        url = "https://nominatim.openstreetmap.org/search"
        
        params = {
            "q": address,
            "format": "json",
            "limit": 1
        }
        
        headers = {
            # Nominatim STRICTLY requires a custom User-Agent
            "User-Agent": "Waypoint-Smart-Dispatcher/1.0"
        }

        async with httpx.AsyncClient() as client:
            resp = await client.get(url, params=params, headers=headers)
            
            # Respect Nominatim's strict 1 request per second rate limit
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

