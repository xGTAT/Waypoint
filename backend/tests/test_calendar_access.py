"""Sync must report missing Calendar access clearly instead of a 500 or a silent 0."""
from fastapi.testclient import TestClient

from app.core.security import get_current_user
from app.services import calendar_sync
from main import app


def test_sync_reports_calendar_access_problem(monkeypatch):
    async def boom(self, user_id):
        raise calendar_sync.CalendarAccessError("access_denied")

    monkeypatch.setattr(calendar_sync.CalendarSyncService, "sync_user_events", boom)
    app.dependency_overrides[get_current_user] = lambda: {"sub": "u1", "email": "t"}
    try:
        r = TestClient(app).post("/calendar/sync")
    finally:
        app.dependency_overrides.clear()
    assert r.status_code == 409
    assert r.json()["detail"]["code"] == "access_denied"


def _settings(key):
    from app.core.config import Settings
    return Settings(supabase_url="http://x", supabase_anon_key="x", supabase_service_role_key="x", encryption_key=key, google_client_id="x", google_client_secret="x")


def test_wrong_key_is_token_unreadable_not_raw_invalidtag():
    import base64, os, pytest
    from app.core import security
    k1 = os.urandom(32).hex()
    k2 = os.urandom(32).hex()
    stored = security.encrypt_token("refresh-secret", _settings(k1))
    assert security.decrypt_token(stored, _settings(k1)) == "refresh-secret"
    with pytest.raises(security.TokenUnreadable) as e:
        security.decrypt_token(stored, _settings(k2))
    assert "refresh-secret" not in str(e.value)
    for bad in ("not base64 !!", "", "AAAA"):
        with pytest.raises(security.TokenUnreadable):
            security.decrypt_token(bad, _settings(k1))


def test_a_token_the_key_can_no_longer_read_is_discarded_and_reads_as_not_connected(monkeypatch):
    """A rotated ENCRYPTION_KEY leaves a token nobody can ever decrypt. Keeping it would fail
    every sync forever; dropping it turns the screen into a Reconnect button that works."""
    import base64, os
    from app.core import security
    k1 = os.urandom(32).hex()
    k2 = os.urandom(32).hex()
    stored = security.encrypt_token("t", _settings(k1))
    cleared = []

    class Q:
        def select(self, *a): return self
        def eq(self, *a): return self
        def update(self, patch): cleared.append(patch); return self
        def execute(self): return type("R", (), {"data": [{"google_cal_token": stored}]})()
    class DB:
        def table(self, n): return Q()
    monkeypatch.setattr(calendar_sync, "get_service_client", lambda: DB())
    from app.core.config import get_settings
    app.dependency_overrides[get_current_user] = lambda: {"sub": "u1", "email": "t"}
    app.dependency_overrides[get_settings] = lambda: _settings(k2)
    try:
        r = TestClient(app).post("/calendar/sync")
    finally:
        app.dependency_overrides.clear()
    assert r.status_code == 409
    d = r.json()["detail"]
    # The dead token is gone, and the connection reads as missing, which is the state the app
    # answers with a Reconnect button.
    assert cleared == [{"google_cal_token": None}]
    assert d["code"] == "not_connected" and "reconnect" in d["message"].lower()


def test_a_refused_sync_logs_a_greppable_line_with_the_code(monkeypatch, caplog):
    """Render's logs are the only place the real cause is visible: the API body is unchanged."""
    import logging

    async def boom(self, user_id):
        raise calendar_sync.CalendarAccessError("token_unreadable", "decrypt failed: InvalidTag")

    monkeypatch.setattr(calendar_sync.CalendarSyncService, "sync_user_events", boom)
    app.dependency_overrides[get_current_user] = lambda: {"sub": "user-42", "email": "t"}
    try:
        with caplog.at_level(logging.WARNING, logger="waypoint.calendar"):
            r = TestClient(app).post("/calendar/sync")
    finally:
        app.dependency_overrides.clear()
    assert r.status_code == 409
    assert r.json()["detail"]["code"] == "token_unreadable"
    lines = [rec.getMessage() for rec in caplog.records if "calendar_sync_refused" in rec.getMessage()]
    assert lines == [
        "calendar_sync_refused code=token_unreadable user_id=user-42 detail=decrypt failed: InvalidTag"
    ]


def test_the_code_survives_without_a_detail(monkeypatch, caplog):
    import logging

    async def boom(self, user_id):
        raise calendar_sync.CalendarAccessError("not_connected")

    monkeypatch.setattr(calendar_sync.CalendarSyncService, "sync_user_events", boom)
    app.dependency_overrides[get_current_user] = lambda: {"sub": "u1", "email": "t"}
    try:
        with caplog.at_level(logging.WARNING, logger="waypoint.calendar"):
            TestClient(app).post("/calendar/sync")
    finally:
        app.dependency_overrides.clear()
    assert "calendar_sync_refused code=not_connected user_id=u1 detail=none" in [
        rec.getMessage() for rec in caplog.records
    ]
