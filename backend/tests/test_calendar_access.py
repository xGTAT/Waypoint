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
