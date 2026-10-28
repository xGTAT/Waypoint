"""Regression: POST /calendar/sync must return 200 with a real events_synced count.

The b14d563 refactor split the upsert batch into base_rows/geo_rows but left
`return len(rows)` at the end of sync_user_events, so every non-empty sync ended
in NameError -> 500, and the empty-fetch guard's bare `return` (None) 500'd too.
"""
from datetime import datetime, timedelta, timezone

from fastapi.testclient import TestClient

from app.core.security import get_current_user
from app.services import calendar_sync
from main import app


def _settings():
    from app.core.config import Settings
    return Settings(supabase_url="http://x", supabase_anon_key="x",
                    supabase_service_role_key="x", encryption_key="00" * 32,
                    google_client_id="x", google_client_secret="x")


class _Q:
    """Any-table query stub: chains no-op, execute() serves per-table canned rows."""

    def __init__(self, db, table):
        self.db, self.table = db, table

    def select(self, *a, **k): return self
    def eq(self, *a, **k): return self
    def gte(self, *a, **k): return self
    def lt(self, *a, **k): return self
    def order(self, *a, **k): return self
    def limit(self, *a, **k): return self
    def is_(self, *a, **k): return self
    def delete(self, *a, **k): return self
    def in_(self, *a, **k): return self
    @property
    def not_(self): return self

    def upsert(self, rows, on_conflict=None):
        self.db.upserts.append((self.table, rows))
        return self

    def execute(self):
        return type("R", (), {"data": self.db.results.get(self.table, [])})()


class _DB:
    def __init__(self, token="enc"):
        self.results = {"users": [{"google_cal_token": token}]}
        self.upserts = []

    def table(self, name):
        return _Q(self, name)


class _CalEvents:
    def __init__(self, items):
        self.items = items

    def list(self, **k):
        return self

    def execute(self):
        return {"items": self.items}


class _Cal:
    def __init__(self, items):
        self._events = _CalEvents(items)

    def events(self):
        return self._events


def _ev(i):
    start = datetime.now(timezone.utc) + timedelta(hours=2 + i)
    end = start + timedelta(hours=1)
    return {"id": f"g{i}", "summary": f"Event {i}", "location": "VIT Pune",
            "start": {"dateTime": start.isoformat()}, "end": {"dateTime": end.isoformat()}}


def _run_sync(monkeypatch, items):
    db = _DB()
    monkeypatch.setattr(calendar_sync, "get_service_client", lambda: db)
    monkeypatch.setattr(calendar_sync, "decrypt_token", lambda enc, settings: "refresh")
    monkeypatch.setattr(calendar_sync, "build", lambda *a, **k: _Cal(items))

    async def _geo(self, address):
        return 18.46, 73.86
    monkeypatch.setattr(calendar_sync.CalendarSyncService, "_geocode_address", _geo)

    from app.core.config import get_settings
    app.dependency_overrides[get_current_user] = lambda: {"sub": "u1", "email": "t"}
    app.dependency_overrides[get_settings] = _settings
    try:
        r = TestClient(app).post("/calendar/sync")
    finally:
        app.dependency_overrides.clear()
    return r, db


def test_sync_endpoint_returns_200_and_count_for_nonempty_fetch(monkeypatch):
    r, db = _run_sync(monkeypatch, [_ev(1), _ev(2)])
    assert r.status_code == 200, r.text
    assert r.json()["events_synced"] == 2
    assert any(table == "calendar_events" for table, _ in db.upserts)


def test_sync_endpoint_returns_200_and_zero_for_empty_fetch(monkeypatch):
    r, db = _run_sync(monkeypatch, [])
    assert r.status_code == 200, r.text
    assert r.json()["events_synced"] == 0
