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


class _Rpc:
    def __init__(self, log, fail):
        self.log, self.fail = log, fail

    def execute(self):
        if self.fail:
            raise RuntimeError("boom")


class _AtomicDb:
    """Records rpc calls and any table access. The atomic delete must use the rpc only."""
    def __init__(self, fail=False):
        self.rpcs, self.tables, self.fail = [], [], fail

    def rpc(self, name, params):
        self.rpcs.append((name, params))
        return _Rpc(self.rpcs, self.fail)

    def table(self, name):
        self.tables.append(name)
        raise AssertionError("atomic delete must not touch tables directly")


def _call(monkeypatch, db, confirm=places.CONFIRM_PHRASE, enabled=True):
    monkeypatch.setattr(places, "get_service_client", lambda: db)
    if enabled:
        monkeypatch.setenv("SAVED_DATA_RPC_ENABLED", "true")
    else:
        monkeypatch.delenv("SAVED_DATA_RPC_ENABLED", raising=False)
    return asyncio.run(places.delete_saved_data({"sub": "user-1"}, confirm))


def test_atomic_delete_is_one_rpc_scoped_to_the_verified_user(monkeypatch):
    db = _AtomicDb()
    assert _call(monkeypatch, db) == {"deleted": True}
    assert db.rpcs == [("delete_saved_data", {"p_user_id": "user-1"})]
    assert db.tables == []          # never touches users, calendar_events or any table directly


@pytest.mark.parametrize("confirm", [None, "", "delete saved data", "DELETE SAVED DATA "])
def test_wrong_or_missing_confirmation_is_400_and_does_nothing(monkeypatch, confirm):
    db = _AtomicDb()
    with pytest.raises(HTTPException) as e:
        _call(monkeypatch, db, confirm=confirm)
    assert e.value.status_code == 400 and db.rpcs == [] and db.tables == []


def test_capability_off_is_503_and_does_nothing(monkeypatch):
    db = _AtomicDb()
    with pytest.raises(HTTPException) as e:
        _call(monkeypatch, db, enabled=False)
    assert e.value.status_code == 503 and db.rpcs == [] and db.tables == []


def test_rpc_failure_is_500_nothing_changed_and_no_partial_message(monkeypatch):
    db = _AtomicDb(fail=True)
    with pytest.raises(HTTPException) as e:
        _call(monkeypatch, db)
    assert e.value.status_code == 500
    assert "Nothing was changed" in e.value.detail and "were deleted" not in e.value.detail
    assert db.tables == []          # no fallback to the old two-step delete
