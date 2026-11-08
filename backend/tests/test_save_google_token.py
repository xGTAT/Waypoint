"""POST /auth/save-google-token: legacy provider-token hand-off and the native
Android server-auth-code exchange, including Google's no-refresh-token cases."""
from fastapi import HTTPException
from fastapi.testclient import TestClient

from app.api import auth as auth_api
from app.core.security import get_current_user
from main import app


class FakeQuery:
    def __init__(self, db):
        self.db = db

    def update(self, values):
        self.db.updated.append(values)
        return self

    def select(self, cols):
        return self

    def eq(self, col, val):
        return self

    def execute(self):
        class R:
            data = self.db.rows
        return R()


class FakeDB:
    def __init__(self, rows=None):
        self.rows = rows or []
        self.updated = []

    def table(self, name):
        return FakeQuery(self)


def _client(db):
    app.dependency_overrides[get_current_user] = lambda: {"sub": "u1", "email": "t"}
    return TestClient(app)


def _teardown():
    app.dependency_overrides.clear()


def test_provider_refresh_token_path_unchanged(monkeypatch):
    db = FakeDB()
    monkeypatch.setattr(auth_api, "get_service_client", lambda: db)
    try:
        r = _client(db).post("/auth/save-google-token", json={"provider_refresh_token": "tok-abc"})
    finally:
        _teardown()
    assert r.status_code == 200
    assert r.json()["message"] == "Google Calendar token saved successfully."
    assert len(db.updated) == 1
    stored = db.updated[0]["google_cal_token"]
    assert stored and stored != "tok-abc"  # encrypted at rest


def test_server_auth_code_exchanged_and_stored(monkeypatch):
    db = FakeDB()
    monkeypatch.setattr(auth_api, "get_service_client", lambda: db)

    async def fake_exchange(code, settings):
        assert code == "auth-code-1"
        return {"access_token": "at", "refresh_token": "rt-1"}

    monkeypatch.setattr(auth_api, "exchange_server_auth_code", fake_exchange)
    try:
        r = _client(db).post("/auth/save-google-token", json={"server_auth_code": "auth-code-1"})
    finally:
        _teardown()
    assert r.status_code == 200
    assert r.json()["message"] == "Google Calendar token saved successfully."
    assert db.updated and db.updated[0]["google_cal_token"] != "rt-1"


def test_server_auth_code_without_refresh_but_token_already_stored(monkeypatch):
    db = FakeDB(rows=[{"google_cal_token": "enc-existing"}])
    monkeypatch.setattr(auth_api, "get_service_client", lambda: db)

    async def fake_exchange(code, settings):
        return {"access_token": "at"}  # returning user: no new refresh token

    monkeypatch.setattr(auth_api, "exchange_server_auth_code", fake_exchange)
    try:
        r = _client(db).post("/auth/save-google-token", json={"server_auth_code": "c"})
    finally:
        _teardown()
    assert r.status_code == 200
    assert r.json()["message"] == "Google Calendar already connected."
    assert db.updated == []  # existing token untouched


def test_server_auth_code_without_refresh_and_none_stored_is_400(monkeypatch):
    db = FakeDB(rows=[{"google_cal_token": None}])
    monkeypatch.setattr(auth_api, "get_service_client", lambda: db)

    async def fake_exchange(code, settings):
        return {"access_token": "at"}

    monkeypatch.setattr(auth_api, "exchange_server_auth_code", fake_exchange)
    try:
        r = _client(db).post("/auth/save-google-token", json={"server_auth_code": "c"})
    finally:
        _teardown()
    assert r.status_code == 400
    assert "refresh token" in r.json()["detail"]


def test_exchange_failure_is_502(monkeypatch):
    db = FakeDB()
    monkeypatch.setattr(auth_api, "get_service_client", lambda: db)

    async def fake_exchange(code, settings):
        raise HTTPException(status_code=502, detail="Google rejected the authorization code (invalid_grant).")

    monkeypatch.setattr(auth_api, "exchange_server_auth_code", fake_exchange)
    try:
        r = _client(db).post("/auth/save-google-token", json={"server_auth_code": "stale"})
    finally:
        _teardown()
    assert r.status_code == 502
    assert "invalid_grant" in r.json()["detail"]


def test_empty_body_is_422():
    try:
        r = _client(FakeDB()).post("/auth/save-google-token", json={})
    finally:
        _teardown()
    assert r.status_code == 422
