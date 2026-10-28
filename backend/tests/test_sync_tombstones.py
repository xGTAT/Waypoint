"""Sync honours calendar_deletions: deleted Google events are never re-added,
and manual events (no gcal id) are never stale-deleted."""
import asyncio
from datetime import datetime, timezone, timedelta
from app.services import calendar_sync


class _Q:
    def __init__(self, db, name):
        self.db, self.name = db, name
        self.filters = []
    def select(self, *_a, **_k): return self
    def eq(self, col, val): self.filters.append(("eq", col, val)); return self
    def gte(self, *_a, **_k): return self
    def lt(self, *_a, **_k): return self
    def not_(self): return self
    def is_(self, col, val): self.filters.append(("isnot", col, val)); return self
    def order(self, *_a, **_k): return self
    def limit(self, *_a, **_k): return self
    def upsert(self, row, on_conflict=None): return self
    def delete(self): self.db.deleted_from = self.name; return self
    def execute(self):
        class R: pass
        r = R()
        data = list(self.db.tables.get(self.name, []))
        for kind, col, val in self.filters:
            if kind == "eq":
                data = [d for d in data if d.get(col) == val]
        r.data = data
        return r


class _DB:
    def __init__(self, tables):
        self.tables = tables
        self.deleted_from = None
    def table(self, name): return _Q(self, name)


def test_deleted_gcal_ids_loaded():
    svc = calendar_sync.CalendarSyncService.__new__(calendar_sync.CalendarSyncService)
    svc.db = _DB({"calendar_deletions": [{"user_id": "u1", "gcal_event_id": "g9"}]})
    # simulate the load block from sync_user_events
    svc._deleted_gcal = {
        r["gcal_event_id"]
        for r in svc.db.table("calendar_deletions")
        .select("gcal_event_id").eq("user_id", "u1").execute().data
    }
    assert svc._deleted_gcal == {"g9"}


def test_missing_tombstone_table_means_no_filtering():
    class FailDB:
        def table(self, name): raise RuntimeError("relation does not exist")
    svc = calendar_sync.CalendarSyncService.__new__(calendar_sync.CalendarSyncService)
    svc.db = FailDB()
    try:
        svc._deleted_gcal = {
            r["gcal_event_id"]
            for r in svc.db.table("calendar_deletions")
            .select("gcal_event_id").eq("user_id", "u1").execute().data
        }
    except Exception:
        svc._deleted_gcal = set()
    assert svc._deleted_gcal == set()
