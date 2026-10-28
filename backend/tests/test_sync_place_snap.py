"""Sync snaps geocoded event coordinates to the user's own saved places."""
import asyncio
from app.services import calendar_sync


class _Q:
    def __init__(self, db, name):
        self.db, self.name = db, name
    def select(self, *_a, **_k): return self
    def eq(self, *_a, **_k): return self
    def limit(self, *_a, **_k): return self
    def upsert(self, row, on_conflict=None): return self
    def execute(self):
        class R: pass
        r = R(); r.data = self.db.tables.get(self.name, []); return r


class _DB:
    def __init__(self, tables):
        self.tables = tables
    def table(self, name): return _Q(self, name)


COLLEGE = {"id": "p1", "name": "College", "lat": 18.463491, "lng": 73.868471}
GEOCODED = (18.46377, 73.86821)  # Nominatim hit, ~40 m from the saved pin
EV = {"id": "g1", "summary": "DS-1", "location": "VIT Pune, Kondhwa",
      "start": {"dateTime": "2026-11-07T10:00:00+05:30"},
      "end": {"dateTime": "2026-11-07T11:00:00+05:30"}}


def _svc(places, prior=None, geocoded=GEOCODED):
    svc = calendar_sync.CalendarSyncService.__new__(calendar_sync.CalendarSyncService)
    svc.db = _DB({"places": places, "geocode_cache": []})
    svc._prior = prior or {}
    async def geo(addr):
        return geocoded
    svc._geocode_address = geo
    return svc


def test_geocoded_event_snaps_to_nearby_saved_place():
    row = asyncio.run(_svc([COLLEGE])._process_event(EV, "u1"))
    assert row["lat"] == COLLEGE["lat"] and row["lng"] == COLLEGE["lng"]
    assert row["place_id"] == "p1"
    assert row["location_source"] == "calendar"  # calendar text still owns future re-syncs


def test_far_saved_place_does_not_snap():
    far = {"id": "p2", "name": "Home", "lat": 18.52, "lng": 73.86}
    row = asyncio.run(_svc([far])._process_event(EV, "u1"))
    assert row["lat"] == GEOCODED[0] and row["lng"] == GEOCODED[1]
    assert row.get("place_id") is None


def test_place_name_in_location_text_snaps_even_when_geocode_is_far():
    ev = dict(EV, location="College")  # geocode lands far away, name match still wins
    row = asyncio.run(_svc([COLLEGE], geocoded=(18.60, 73.90))._process_event(ev, "u1"))
    assert row["lat"] == COLLEGE["lat"] and row["lng"] == COLLEGE["lng"]
    assert row["place_id"] == "p1"


def test_existing_geocoded_row_heals_to_saved_pin():
    prior = {"g1": {"gcal_event_id": "g1", "location_source": "calendar",
                    "location_name": EV["location"], "lat": GEOCODED[0], "lng": GEOCODED[1]}}
    row = asyncio.run(_svc([COLLEGE], prior=prior)._process_event(EV, "u1"))
    assert row["lat"] == COLLEGE["lat"] and row["lng"] == COLLEGE["lng"]
    assert row["place_id"] == "p1"


def test_user_assigned_place_untouched():
    prior = {"g1": {"gcal_event_id": "g1", "location_source": "user",
                    "location_name": "College", "lat": 18.464, "lng": 73.867}}
    row = asyncio.run(_svc([COLLEGE], prior=prior)._process_event(EV, "u1"))
    assert "lat" not in row and "place_id" not in row  # base-columns-only row


def test_no_saved_places_keeps_geocode():
    row = asyncio.run(_svc([])._process_event(EV, "u1"))
    assert row["lat"] == GEOCODED[0] and row["lng"] == GEOCODED[1]
