import asyncio
import httpx
import pytest
from fastapi import HTTPException
from uuid import uuid4
from app.api import places


class _Err(Exception):
    def __init__(self, code):
        super().__init__("db")
        self.code = code


class _Tbl:
    def __init__(self, exc):
        self.exc = exc
    def delete(self): return self
    def eq(self, *a): return self
    def execute(self):
        if self.exc:
            raise self.exc


class _DB:
    def __init__(self, exc): self.exc = exc
    def table(self, n): return _Tbl(self.exc)


def _call(monkeypatch, exc):
    monkeypatch.setattr(places, "get_service_client", lambda: _DB(exc))
    return asyncio.run(places.delete_place(uuid4(), {"sub": "u1"}))


def test_fk_violation_is_409(monkeypatch):
    with pytest.raises(HTTPException) as e:
        _call(monkeypatch, _Err("23503"))
    assert e.value.status_code == 409


def test_unknown_error_is_friendly_500_with_safe_log(monkeypatch, caplog):
    with caplog.at_level("ERROR"):
        with pytest.raises(HTTPException) as e:
            _call(monkeypatch, _Err("XX000"))
    assert e.value.status_code == 500
    assert "Couldn't confirm" in e.value.detail
    assert "db" not in e.value.detail.replace("Couldn't", "")  # no raw exception text to the client
    assert "place delete failed: _Err code=XX000" in caplog.text


def test_success_returns_none(monkeypatch):
    assert _call(monkeypatch, None) is None


@pytest.mark.parametrize("exc", [httpx.ReadTimeout("slow"), httpx.RemoteProtocolError("closed")])
def test_transport_errors_are_friendly_500_and_log_the_type(monkeypatch, caplog, exc):
    with caplog.at_level("ERROR"):
        with pytest.raises(HTTPException) as e:
            _call(monkeypatch, exc)
    assert e.value.status_code == 500
    assert "Couldn't confirm" in e.value.detail
    assert "slow" not in e.value.detail and "closed" not in e.value.detail
    assert "place delete failed: %s code=None" % type(exc).__name__ in caplog.text