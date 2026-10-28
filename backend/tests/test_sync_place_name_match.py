"""Sync matches a saved place by NAME from the calendar location text, without any
geocode call: vague locations that cannot be geocoded still land on the user's pin."""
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
EV = {"id": "g1", "summary": "DS-1", "location": "Room 1321, College",
      "start": {"dateTime": "2026-11-07T10:00:00+05:30"},
      "end": {"dateTime": "2026-11-07T11:00:00+05:30"}}


def _svc(places, geocode_raises=True):
    svc = calendar_sync.CalendarSyncService.__new__(calendar_sync.CalendarSyncService)
    svc.db = _DB({"places": places, "geocode_cache": []})
    svc._prior = {}
    async def geo(addr):
        if geocode_raises:
            raise AssertionError("geocode must not be called when a place name matches")
        return None, None
    svc._geocode_address = geo
    return svc


def test_named_place_skips_geocode_entirely():
    row = asyncio.run(_svc([COLLEGE])._process_event(EV, "u1"))
    assert row["lat"] == COLLEGE["lat"] and row["lng"] == COLLEGE["lng"]
    assert row["place_id"] == "p1"
    assert row["location_name"] == EV["location"]


def test_named_place_rescues_ungeocodable_location():
    ev = dict(EV, location="Room 1321")  # Nominatim finds nothing for this
    row = asyncio.run(_svc([COLLEGE], geocode_raises=False)._process_event(ev, "u1"))
    # no name in the text: geocode fails, event keeps its name but has no pin
    assert row["lat"] is None and row["location_name"] == "Room 1321"


def test_whole_text_inside_place_name_matches():
    ev = dict(EV, location="college")  # short text, place named "College"
    row = asyncio.run(_svc([COLLEGE])._process_event(ev, "u1"))
    assert row["place_id"] == "p1"


def test_two_letter_place_name_never_matches():
    tiny = {"id": "p9", "name": "G", "lat": 1.0, "lng": 1.0}
    ev = dict(EV, location="g block")  # single-letter place names never match
    row = asyncio.run(_svc([tiny], geocode_raises=False)._process_event(ev, "u1"))
    assert row.get("place_id") is None
