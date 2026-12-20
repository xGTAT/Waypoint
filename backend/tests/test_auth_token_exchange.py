"""A failed Google code exchange must name Google's own error in the log.

The four 502s on POST /auth/save-google-token on 2026-12-20 left nothing in Render's log
beyond the status code, so a wrong client/secret pair and a spent one-time code looked
identical. These tests pin the greppable line, and prove the client secret never reaches it.
"""
import logging

import httpx
from fastapi.testclient import TestClient

from app.api import auth as auth_api
from app.core import security
from app.core.config import Settings, get_settings
from app.core.security import get_current_user
from main import app

SECRET = "test-client-secret-that-must-never-be-logged"
CLIENT_ID = "47630078561-test.apps.googleusercontent.com"


def _settings() -> Settings:
    return Settings(
        supabase_url="http://x",
        supabase_anon_key="x",
        supabase_service_role_key="x",
        encryption_key="00" * 32,
        google_client_id=CLIENT_ID,
        google_client_secret=SECRET,
    )


class _Resp:
    def __init__(self, status_code: int, payload: dict | None = None):
        self.status_code = status_code
        self._payload = payload

    def json(self):
        if self._payload is None:
            raise ValueError("no json body")
        return self._payload


def _fake_httpx(monkeypatch, response=None, error=None):
    class FakeClient:
        def __init__(self, *a, **kw):
            pass

        async def __aenter__(self):
            return self

        async def __aexit__(self, *exc):
            return False

        async def post(self, url, data=None, **kw):
            if error is not None:
                raise error
            return response

    monkeypatch.setattr(auth_api.httpx, "AsyncClient", FakeClient)


def _post(monkeypatch, caplog, response=None, error=None):
    _fake_httpx(monkeypatch, response=response, error=error)
    app.dependency_overrides[get_current_user] = lambda: {"sub": "u1"}
    app.dependency_overrides[get_settings] = _settings
    try:
        with caplog.at_level(logging.INFO, logger="waypoint.auth"):
            return TestClient(app).post(
                "/auth/save-google-token", json={"server_auth_code": "4/0Abogus_code"}
            )
    finally:
        app.dependency_overrides.clear()


def _exchange_lines(caplog) -> list[str]:
    return [m for m in caplog.messages if m.startswith("google_token_exchange")]


def test_a_rejected_code_logs_googles_error_code_and_the_client_id(monkeypatch, caplog):
    r = _post(
        monkeypatch,
        caplog,
        response=_Resp(400, {"error": "invalid_grant", "error_description": "Bad Request"}),
    )

    assert r.status_code == 502
    assert "invalid_grant" in r.json()["detail"]

    line = next(m for m in _exchange_lines(caplog) if m.startswith("google_token_exchange_failed"))
    assert "status=400" in line
    assert "error=invalid_grant" in line
    assert "description=Bad Request" in line
    assert f"client_id={CLIENT_ID}" in line
    assert SECRET not in line


def test_a_bad_client_secret_is_a_different_logged_error(monkeypatch, caplog):
    """invalid_client means the server's own credentials are wrong, not the user's code."""
    r = _post(
        monkeypatch,
        caplog,
        response=_Resp(401, {"error": "invalid_client", "error_description": "Unauthorized"}),
    )

    assert r.status_code == 502
    line = next(m for m in _exchange_lines(caplog) if m.startswith("google_token_exchange_failed"))
    assert "error=invalid_client" in line
    assert SECRET not in line


def test_google_unreachable_is_logged_instead_of_a_bare_500(monkeypatch, caplog):
    r = _post(monkeypatch, caplog, error=httpx.ConnectTimeout("timed out"))

    assert r.status_code == 502
    line = next(m for m in _exchange_lines(caplog) if m.startswith("google_token_exchange_failed"))
    assert "stage=request" in line
    assert "error=ConnectTimeout" in line
    assert SECRET not in line


def test_a_good_code_stores_the_refresh_token_and_logs_the_outcome(monkeypatch, caplog):
    stored: dict = {}

    class Q:
        def update(self, patch):
            stored.update(patch)
            return self

        def eq(self, *a):
            return self

        def execute(self):
            return type("R", (), {"data": [{"id": "u1"}]})()

    class DB:
        def table(self, name):
            return Q()

    monkeypatch.setattr(auth_api, "get_service_client", lambda: DB())

    r = _post(monkeypatch, caplog, response=_Resp(200, {"access_token": "a", "refresh_token": "rt-123"}))

    assert r.status_code == 200
    assert security.decrypt_token(stored["google_cal_token"], _settings()) == "rt-123"
    assert any(m.startswith("google_token_exchange_ok") and "refresh_token=yes" in m for m in caplog.messages)
    assert any(m.startswith("google_token_saved") for m in caplog.messages)


def test_an_exchange_without_a_refresh_token_says_so_in_the_log(monkeypatch, caplog):
    """Google only returns a refresh token on a first consent; the log has to show that case."""

    class Q:
        def select(self, *a):
            return self

        def eq(self, *a):
            return self

        def execute(self):
            return type("R", (), {"data": [{"google_cal_token": None}]})()

    class DB:
        def table(self, name):
            return Q()

    monkeypatch.setattr(auth_api, "get_service_client", lambda: DB())

    r = _post(monkeypatch, caplog, response=_Resp(200, {"access_token": "a"}))

    assert r.status_code == 400
    assert any(m.startswith("google_token_exchange_ok") and "refresh_token=no" in m for m in caplog.messages)
