import asyncio

import pytest
from fastapi import HTTPException

from app.api import places


class _Q:
    def __init__(self, log, table):
        self.log, self.table, self.op, self.filters = log, table, None, []

    def delete(self):
        self.op = "delete"
        return self

    def eq(self, col, val):
        self.filters.append((col, val))
        return self

    def execute(self):
        self.log.append((self.table, self.op, tuple(self.filters)))


class _Db:
    def __init__(self):
        self.log = []

    def table(self, name):
        return _Q(self.log, name)


def test_delete_saved_data_is_scoped_to_user_places_and_categories(monkeypatch):
    db = _Db()
    monkeypatch.setattr(places, "get_service_client", lambda: db)
    asyncio.run(places.delete_saved_places_and_categories({"sub": "user-1"}))
    assert db.log == [
        ("places", "delete", (("user_id", "user-1"),)),
        ("event_categories", "delete", (("user_id", "user-1"),)),
    ]
    touched = {t for t, _, _ in db.log}
    assert "users" not in touched and "calendar_events" not in touched

def test_second_delete_failure_reports_partial(monkeypatch):
    db = _Db()
    real = db.table

    def table(name):
        q = real(name)
        if name == "event_categories":
            q.execute = lambda: (_ for _ in ()).throw(RuntimeError("boom"))
        return q

    db.table = table
    monkeypatch.setattr(places, "get_service_client", lambda: db)
    with pytest.raises(HTTPException) as e:
        asyncio.run(places.delete_saved_places_and_categories({"sub": "user-1"}))
    assert e.value.status_code == 500
    assert "Saved places were deleted" in e.value.detail
    assert [x[0] for x in db.log] == ["places"]
