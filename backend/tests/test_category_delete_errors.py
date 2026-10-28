import asyncio
import pytest
from fastapi import HTTPException
from app.api import preferences


class _Err(Exception):
    def __init__(self, code):
        super().__init__("db")
        self.code = code


class _Q:
    def __init__(self, db): self.db, self.op = db, None
    def select(self, *_a): self.op = "select"; return self
    def delete(self): self.op = "delete"; return self
    def eq(self, *_a): return self
    def execute(self):
        if self.op == "select":
            return type("R", (), {"data": [{"is_default": False}]})()
        if self.db.exc:
            raise self.db.exc
        return type("R", (), {"data": []})()


class _DB:
    def __init__(self, exc=None): self.exc = exc
    def table(self, _n): return _Q(self)


def _call(monkeypatch, exc):
    monkeypatch.setattr(preferences, "get_service_client", lambda: _DB(exc))
    return asyncio.run(preferences.delete_category(3, {"sub": "u1"}))


def test_a_category_still_used_by_events_is_409_not_500(monkeypatch):
    with pytest.raises(HTTPException) as e:
        _call(monkeypatch, _Err("23503"))
    assert e.value.status_code == 409


def test_other_errors_are_not_hidden(monkeypatch):
    with pytest.raises(_Err):
        _call(monkeypatch, _Err("XX000"))


def test_success_returns_none(monkeypatch):
    assert _call(monkeypatch, None) is None
