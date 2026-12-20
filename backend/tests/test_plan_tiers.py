"""Tiered plan-cache TTL (adaptive refresh schedule) and plan-observation logging."""
import asyncio
from datetime import datetime, timedelta, timezone
from types import SimpleNamespace

import pytest

from app.api import dispatch
from app.services import dispatch as d


def test_ttl_tiers():
    assert dispatch._plan_ttl_s(1000) == dispatch._PLAN_TTL_FAR_S
    assert dispatch._plan_ttl_s(181) == dispatch._PLAN_TTL_FAR_S
    assert dispatch._plan_ttl_s(180) == dispatch._PLAN_TTL_MID_S
    assert dispatch._plan_ttl_s(61) == dispatch._PLAN_TTL_MID_S
    assert dispatch._plan_ttl_s(60) == dispatch._PLAN_TTL_LIVE_S
    assert dispatch._plan_ttl_s(0) == dispatch._PLAN_TTL_LIVE_S
    assert dispatch._plan_ttl_s(-30) == dispatch._PLAN_TTL_LIVE_S


class _Q:
    def __init__(self, db, name):
        self.db, self.name = db, name
    def select(self, *_a, **_k): return self
    def eq(self, *_a, **_k): return self
    def insert(self, row):
        self.db.inserts.append((self.name, row))
        if self.db.fail_insert: raise RuntimeError("table missing")
        return self
    def execute(self):
        class R: pass
        r = R(); r.data = self.db.t.get(self.name, []); return r


class FakeDB:
    def __init__(self, minutes_out=300, fail_insert=False):
        self.t = {
            "calendar_events": [{
                "id": "00000000-0000-0000-0000-0000000000e1", "title": "t", "category_id": None, "buffer_override_minutes": None,
                "lat": 18.551234, "lng": 73.867890,
                "start_time": (datetime.now(timezone.utc) + timedelta(minutes=minutes_out)).isoformat(),
            }],
            "users": [{"id": "u1", "home_lat": 18.52, "home_lng": 73.85, "default_buffer_minutes": 10}],
        }
        self.inserts = []
        self.fail_insert = fail_insert
    def table(self, name): return _Q(self, name)


def _settings():
    return SimpleNamespace(traffic_enabled=True, tomtom_monthly_limit=10, tomtom_api_key="k", tomtom_user_daily_limit=150)


def _build(user_id="u1", event_id="00000000-0000-0000-0000-0000000000e1", polyline=False, origin_mode="auto", db=None, **kw):
    return asyncio.run(dispatch.build_plan(user_id, event_id, _settings(), db=db, polyline=polyline, origin_mode=origin_mode, **kw))


@pytest.fixture
def cache_setup(monkeypatch):
    dispatch._PLAN_CACHE.clear(); dispatch._PLAN_LOCKS.clear()
    built = {"n": 0}
    now = datetime.now(timezone.utc)

    async def fake_build(user_id, event_id, settings, polyline=False, origin_mode="auto", db=None, fetch=dispatch.fetch_routes, now=None, prefetched=None):
        built["n"] += 1
        from app.models.waypoint import DispatchPlan, RouteSummary
        def route(label):
            return RouteSummary(label=label, distance_m=1000, travel_minutes=10, free_flow_minutes=8,
                                traffic_delay_minutes=2, congested=False, polyline=[], maps_url="u")
        ts = now or datetime.now(timezone.utc)
        return DispatchPlan(event_id=event_id, title="t", event_start=ts, origin="home", buffer_minutes=5,
                            leave_at=ts, state="upcoming", usual=route("usual"), alternative=None,
                            message="m", computed_at=ts)
    monkeypatch.setattr(dispatch, "_build_plan", fake_build)
    return built


def test_far_event_caches_with_far_ttl(cache_setup):
    db = FakeDB(minutes_out=300)
    _build(db=db)
    assert cache_setup["n"] == 1
    entry = list(dispatch._PLAN_CACHE.values())[0]
    assert entry[1] == dispatch._PLAN_TTL_FAR_S
    _build(db=db)   # second call inside the window: reused, no new build
    assert cache_setup["n"] == 1


def test_near_event_uses_live_ttl(cache_setup):
    db = FakeDB(minutes_out=30)
    _build(db=db)
    entry = list(dispatch._PLAN_CACHE.values())[0]
    assert entry[1] == dispatch._PLAN_TTL_LIVE_S


def test_mid_event_uses_mid_ttl(cache_setup):
    db = FakeDB(minutes_out=120)
    _build(db=db)
    entry = list(dispatch._PLAN_CACHE.values())[0]
    assert entry[1] == dispatch._PLAN_TTL_MID_S


# ---- observation logging (runs inside the real _build_plan) ----

def _routes():
    return [d.RouteOption(0, "usual", 1000, 2400, 1500, 900, [(18.52, 73.85), (18.55, 73.87)])]


async def _fetch(_key, _origin, _dest, arrive_at=None, depart_at=None, travel_mode="car"):
    return _routes()


def _real_build(db, monkeypatch, **kw):
    monkeypatch.setattr(dispatch, "get_service_client", lambda: db)
    monkeypatch.setattr(dispatch.usage, "reserve_user_call", lambda *_a, **_k: "ok")
    return asyncio.run(dispatch._build_plan(
        "u1", "00000000-0000-0000-0000-0000000000e1", _settings(),
        fetch=_fetch, now=datetime.now(timezone.utc), **kw))


def test_plan_call_logs_observation(monkeypatch):
    db = FakeDB(minutes_out=300)
    plan = _real_build(db, monkeypatch)
    obs = [r for (t, r) in db.inserts if t == "plan_observations"]
    assert len(obs) == 1
    o = obs[0]
    assert o["user_id"] == "u1" and o["event_id"] == "00000000-0000-0000-0000-0000000000e1"
    assert o["origin_kind"] == "home"
    # coordinates rounded to ~100 m
    assert o["dest_lat"] == round(18.551234, 3) and o["dest_lng"] == round(73.867890, 3)
    assert o["travel_s"] == 2400 and o["free_flow_s"] == 1500 and o["delay_s"] == 900
    assert o["arrive_by"] is False            # 5 h out: beyond the live window
    assert 290 <= o["minutes_to_start"] <= 300
    assert plan.usual.travel_minutes == 40


def test_observation_carries_route_key_and_buckets(monkeypatch):
    db = FakeDB(minutes_out=30)
    _real_build(db, monkeypatch)
    o = [r for (t, r) in db.inserts if t == "plan_observations"][0]
    assert o["provider"] == "tomtom"
    assert o["route_key"] == f"{o['origin_lat']},{o['origin_lng']}>{o['dest_lat']},{o['dest_lng']}"
    from datetime import datetime as _dt, timezone as _tz
    assert o["observed_dow"] == _dt.now(_tz.utc).isoweekday()
    assert 0 <= o["observed_hour"] <= 23


def test_live_window_logs_arrive_by_false(monkeypatch):
    db = FakeDB(minutes_out=30)
    _real_build(db, monkeypatch)
    o = [r for (t, r) in db.inserts if t == "plan_observations"][0]
    assert o["arrive_by"] is False


def test_logging_failure_never_breaks_plan(monkeypatch):
    db = FakeDB(minutes_out=30, fail_insert=True)
    plan = _real_build(db, monkeypatch)
    assert plan.usual.travel_minutes == 40
