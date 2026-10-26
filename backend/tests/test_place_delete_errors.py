import asyncio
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


def test_unknown_error_is_not_masked(monkeypatch):
    with pytest.raises(_Err):
        _call(monkeypatch, _Err("XX000"))


def test_success_returns_none(monkeypatch):
    assert _call(monkeypatch, None) is None
