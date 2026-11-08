import asyncio
from app.services import calendar_sync


class _Q:
    def __init__(self, sink):
        self.sink = sink
    def upsert(self, row, on_conflict=None):
        self.sink.append(row)
        return self
    def execute(self):
        class R:
            data = [{}]
        return R()


class _DB:
    def __init__(self):
        self.rows = []
    def table(self, name):
        return _Q(self.rows)


def _run(prior_source):
    svc = calendar_sync.CalendarSyncService.__new__(calendar_sync.CalendarSyncService)
    svc.db = _DB()
    svc._prior = {"g1": {"gcal_event_id": "g1", "location_source": prior_source,
                         "location_name": None, "lat": None, "lng": None}}
    async def boom(addr):
        raise AssertionError("must not geocode")
    svc._geocode_address = boom
    ev = {"id": "g1", "summary": "Class", "location": "VIT Pune",
          "start": {"dateTime": "2026-10-27T10:00:00+05:30"},
          "end": {"dateTime": "2026-10-27T11:00:00+05:30"}}
    # _process_event builds the row; the caller (sync_user_events) upserts the batch.
    return asyncio.run(svc._process_event(ev, "u1"))


def test_sync_keeps_cleared_place():
    row = _run("cleared")
    assert "location_name" not in row and "location_source" not in row and "lat" not in row


def test_sync_keeps_user_place():
    row = _run("user")
    assert "location_name" not in row and "location_source" not in row


def test_sync_applies_calendar_location_when_not_cleared():
    class G(calendar_sync.CalendarSyncService):
        pass
    svc = calendar_sync.CalendarSyncService.__new__(calendar_sync.CalendarSyncService)
    svc.db = _DB()
    svc._prior = {"g1": {"gcal_event_id": "g1", "location_source": None}}
    async def geo(addr):
        return 18.46, 73.86
    svc._geocode_address = geo
    ev = {"id": "g1", "summary": "Class", "location": "VIT Pune",
          "start": {"dateTime": "2026-10-27T10:00:00+05:30"},
          "end": {"dateTime": "2026-10-27T11:00:00+05:30"}}
    row = asyncio.run(svc._process_event(ev, "u1"))
    assert row["location_source"] == "calendar"


def test_keep_rows_flagged_for_separate_upsert():
    assert _run("user").get("_keep_user_place") is True
    assert _run("cleared").get("_keep_user_place") is True


def test_geo_rows_carry_all_place_keys():
    # Rows in the geocoded upsert batch must share one uniform shape: PostgREST
    # fills keys missing in some rows of a batch with NULL, wiping saved places.
    svc = calendar_sync.CalendarSyncService.__new__(calendar_sync.CalendarSyncService)
    svc.db = _DB()
    svc._prior = {"g1": {"gcal_event_id": "g1", "location_source": None}}
    async def geo(addr):
        return None, None
    svc._geocode_address = geo
    ev = {"id": "g1", "summary": "Class", "location": "Somewhere",
          "start": {"dateTime": "2026-10-27T10:00:00+05:30"},
          "end": {"dateTime": "2026-10-27T11:00:00+05:30"}}
    row = asyncio.run(svc._process_event(ev, "u1"))
    for k in ("place_id", "location_name", "lat", "lng", "location", "location_source"):
        assert k in row
