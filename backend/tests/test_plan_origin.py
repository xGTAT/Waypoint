import asyncio
from datetime import datetime, timedelta, timezone
from types import SimpleNamespace
import pytest
from fastapi import HTTPException
from app.api import dispatch
from app.services import dispatch as d

EID = "00000000-0000-4000-8000-0000000000e1"   # DispatchPlan.event_id is a UUID
HOME = (18.5, 73.8)
PHONE = (18.6, 73.9)
DEST = (18.55, 73.85)


class _Q:
    def __init__(self, rows): self.rows = rows
    def select(self, *_a, **_k): return self
    def eq(self, *_a, **_k): return self
    def execute(self): return SimpleNamespace(data=self.rows)


class _DB:
    def __init__(self, home=True, phone=True):
        now = datetime.now(timezone.utc)
        user = {"id": "u1", "default_buffer_minutes": 5,
                "home_lat": HOME[0] if home else None, "home_lng": HOME[1] if home else None}
        if phone:
            user.update({"last_lat": PHONE[0], "last_lng": PHONE[1], "last_location_at": now.isoformat()})
        self.t = {"calendar_events": [{"id": EID, "title": "T", "category_id": None, "buffer_override_minutes": None,
                                       "start_time": (now + timedelta(hours=3)).isoformat(), "lat": DEST[0], "lng": DEST[1]}],
                  "users": [user]}
    def table(self, n): return _Q(self.t.get(n, []))


def _plan(monkeypatch, db, origin_mode, polyline=True):
    seen = {}
    async def fetch(key, origin, dest, arrive_at=None, depart_at=None, travel_mode="car"):
        seen["origin"] = origin
        pts = [(origin[0] + (dest[0] - origin[0]) * i / 11, origin[1] + (dest[1] - origin[1]) * i / 11) for i in range(12)]
        return [d.RouteOption(0, "usual", 5000, 600, 500, 100, pts)]
    monkeypatch.setattr(dispatch, "get_service_client", lambda: db)
    monkeypatch.setattr(dispatch.usage, "reserve_user_call", lambda *_a, **_k: "ok")
    settings = SimpleNamespace(traffic_enabled=True, tomtom_api_key="k", tomtom_monthly_limit=100, tomtom_user_daily_limit=150)
    plan = asyncio.run(dispatch._build_plan("u1", EID, settings, fetch=fetch, polyline=polyline, origin_mode=origin_mode))
    return plan, seen


def test_home_mode_uses_home_even_with_fresh_phone(monkeypatch):
    plan, seen = _plan(monkeypatch, _DB(), "home")
    assert seen["origin"] == HOME and plan.origin == "home"
    assert "origin=18.500000,73.800000" in plan.usual.maps_url


def test_auto_mode_keeps_fresh_phone_for_alerts(monkeypatch):
    plan, seen = _plan(monkeypatch, _DB(), "auto")
    assert seen["origin"] == PHONE and plan.origin == "last_location"


def test_geometry_starts_at_the_origin_and_ends_at_the_event(monkeypatch):
    plan, _ = _plan(monkeypatch, _DB(), "home", polyline=True)
    assert tuple(plan.usual.polyline[0]) == HOME
    last = tuple(plan.usual.polyline[-1])
    assert abs(last[0] - DEST[0]) < 1e-9 and abs(last[1] - DEST[1]) < 1e-9   # 12 points: index 11 is not a multiple of 5, still included


def test_home_mode_without_home_is_a_clear_422(monkeypatch):
    with pytest.raises(HTTPException) as e:
        _plan(monkeypatch, _DB(home=False), "home")
    assert e.value.status_code == 422 and "home location" in e.value.detail


def test_auto_mode_without_home_still_uses_fresh_phone(monkeypatch):
    plan, seen = _plan(monkeypatch, _DB(home=False), "auto")
    assert seen["origin"] == PHONE
