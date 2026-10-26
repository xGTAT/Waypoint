import asyncio

import pytest
from fastapi import HTTPException

from app.api import places
from app.services import saved_data


class Boom(Exception):
    pass


def _db(fail=False, calls=None):
    calls = calls if calls is not None else []

    class Rpc:
        def __init__(self, name, args):
            self.name, self.args = name, args

        def execute(self):
            if fail:
                raise Boom("secret dsn host=db.internal password=x")
            calls.append((self.name, self.args))

    class Db:
        def rpc(self, name, args):
            return Rpc(name, args)

        def table(self, name):
            raise AssertionError("route must use the atomic rpc only")

    return Db(), calls


def _run(user, phrase):
    return asyncio.run(places.delete_saved_data(user, phrase))


def test_route_is_registered_as_delete():
    assert any(
        r.path.endswith("/data/saved") and "DELETE" in r.methods for r in places.router.routes
    )


def test_wrong_phrase_rejected_and_db_untouched(monkeypatch):
    def boom():
        raise AssertionError("db touched")

    monkeypatch.setattr(places, "get_service_client", boom)
    for bad in (None, "", "delete saved data", "yes"):
        with pytest.raises(HTTPException) as e:
            _run({"sub": "u1"}, bad)
        assert e.value.status_code == 400


def test_capability_off_returns_503_and_db_untouched(monkeypatch):
    monkeypatch.delenv("SAVED_DATA_RPC_ENABLED", raising=False)
    db, calls = _db()
    monkeypatch.setattr(places, "get_service_client", lambda: db)
    with pytest.raises(HTTPException) as e:
        _run({"sub": "u1"}, places.CONFIRM_PHRASE)
    assert e.value.status_code == 503
    assert calls == []


def test_right_phrase_calls_rpc_for_this_user_only(monkeypatch):
    monkeypatch.setenv("SAVED_DATA_RPC_ENABLED", "true")
    db, calls = _db()
    monkeypatch.setattr(places, "get_service_client", lambda: db)
    assert _run({"sub": "u1"}, places.CONFIRM_PHRASE) == {"deleted": True}
    assert calls == [("delete_saved_data", {"p_user_id": "u1"})]


def test_rpc_failure_is_500_without_leaking_details(monkeypatch):
    monkeypatch.setenv("SAVED_DATA_RPC_ENABLED", "true")
    db, _ = _db(fail=True)
    monkeypatch.setattr(places, "get_service_client", lambda: db)
    with pytest.raises(HTTPException) as e:
        _run({"sub": "u1"}, places.CONFIRM_PHRASE)
    assert e.value.status_code == 500
    assert "secret" not in e.value.detail and "password" not in e.value.detail
