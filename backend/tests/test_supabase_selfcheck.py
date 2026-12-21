"""The startup self-check: it must report a rejected Supabase key without ever breaking the
service.

The failure it is built for (2026-12-20): the app started and answered /health while every
database call raised `SupabaseException: Invalid API key`, so nothing in the deploy log said
anything was wrong.
"""
import time

import pytest
from fastapi.testclient import TestClient

import main
from app.core import selfcheck
from app.core.config import get_settings
from app.core.security import get_current_user


class _Res:
    def __init__(self, data):
        self.data = data


class _FakeQuery:
    def __init__(self, data, calls):
        self._data, self._calls = data, calls

    def select(self, *args, **kwargs):
        return self

    def limit(self, *args, **kwargs):
        return self

    def execute(self):
        self._calls.append("execute")
        return _Res(self._data)


class _FakeClient:
    """Stands in for the Supabase client; records what the check asked it to do."""

    def __init__(self, data=None, fail=None):
        self._data = [{"id": "u1"}] if data is None else data
        self.fail = fail
        self.tables = []

    def table(self, name):
        self.tables.append(name)
        if self.fail:
            raise self.fail
        return _FakeQuery(self._data, self.tables)


@pytest.fixture(autouse=True)
def _check_enabled(monkeypatch):
    """Every test here runs with the check switched on (conftest switches it off), and signed in:
    /health/details is an operator route behind auth, not a public one."""
    monkeypatch.setenv("SUPABASE_SELF_CHECK", "true")
    get_settings.cache_clear()
    selfcheck.reset()
    main.app.dependency_overrides[get_current_user] = lambda: {"sub": "u1", "email": "u1@example.test"}
    yield
    main.app.dependency_overrides.clear()
    selfcheck.reset()
    get_settings.cache_clear()


def test_ok_when_the_key_is_accepted(monkeypatch):
    fake = _FakeClient()
    monkeypatch.setattr(selfcheck, "get_service_client", lambda: fake)

    assert selfcheck.status() == "ok"
    # It really ran a query, not just built a client.
    assert fake.tables == ["users", "execute"]


def test_error_and_a_loud_log_when_the_key_is_rejected(monkeypatch, caplog):
    def _reject():
        raise RuntimeError("Invalid API key")

    monkeypatch.setattr(selfcheck, "get_service_client", _reject)

    with caplog.at_level("ERROR", logger="waypoint.selfcheck"):
        assert selfcheck.status() == "error"

    assert "SUPABASE_SELFCHECK FAILED" in caplog.text
    assert "Invalid API key" in caplog.text
    assert "SUPABASE_SERVICE_ROLE_KEY" in caplog.text


def test_result_is_cached_for_the_ttl(monkeypatch):
    fake = _FakeClient()
    monkeypatch.setattr(selfcheck, "get_service_client", lambda: fake)

    for _ in range(5):
        assert selfcheck.status() == "ok"

    # Five /health calls, one probe.
    assert fake.tables.count("execute") == 1


def test_a_hanging_probe_is_cut_off(monkeypatch):
    monkeypatch.setattr(selfcheck, "PROBE_TIMEOUT_SECONDS", 0.2)

    def _hang():
        time.sleep(5)
        return True, "never"

    monkeypatch.setattr(selfcheck, "_probe", _hang)

    started = time.monotonic()
    assert selfcheck.status() == "error"
    assert time.monotonic() - started < 2


def test_app_starts_and_health_stays_200_when_the_check_fails(monkeypatch):
    def _reject():
        raise RuntimeError("Invalid API key")

    monkeypatch.setattr(selfcheck, "get_service_client", _reject)

    with TestClient(main.app) as http:
        response = http.get("/health/details")

    assert response.status_code == 200
    body = response.json()
    assert body["status"] == "ok"
    assert body["service"] == "waypoint-backend"
    assert body["supabase"] == "error"


def test_health_reports_ok_when_the_check_passes(monkeypatch):
    fake = _FakeClient()
    monkeypatch.setattr(selfcheck, "get_service_client", lambda: fake)

    with TestClient(main.app) as http:
        body = http.get("/health/details").json()

    assert body["status"] == "ok"
    assert body["supabase"] == "ok"


def test_health_never_fails_even_if_the_check_itself_raises(monkeypatch):
    def _explode():
        raise RuntimeError("boom")

    monkeypatch.setattr(selfcheck, "status", _explode)

    with TestClient(main.app) as http:
        response = http.get("/health/details")

    assert response.status_code == 200
    assert response.json()["supabase"] == "error"
