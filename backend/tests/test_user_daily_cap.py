"""Per-user daily TomTom cap: the two counters move in one call, and a refusal spends nothing."""
import asyncio
from datetime import datetime, timezone
from types import SimpleNamespace

import pytest
from fastapi import HTTPException

from app.api import dispatch, places
from app.services import usage

EID = "00000000-0000-0000-0000-0000000000e1"


class _Res:
    def __init__(self, data):
        self.data = data


class _Rpc:
    def __init__(self, out):
        self.out = out

    def execute(self):
        if isinstance(self.out, Exception):
            raise self.out
        return _Res(self.out)


class _DB:
    def __init__(self, out):
        self.out, self.calls = out, []

    def rpc(self, name, args):
        self.calls.append((name, args))
        return _Rpc(self.out)


def test_outcomes_are_passed_through():
    for out in (usage.OK, usage.USER_LIMIT, usage.GLOBAL_LIMIT):
        assert usage.reserve_user_call(_DB(out), "u1", 150, 18000) == out


def test_arguments_carry_the_user_day_and_month():
    db = _DB(usage.OK)
    usage.reserve_user_call(db, "u1", 150, 18000,
                            now=datetime(2026, 12, 20, 23, 30, tzinfo=timezone.utc))
    name, args = db.calls[0]
    assert name == "reserve_tomtom_call_for_user"
    assert args == {
        "p_user": "u1", "p_day": "2026-12-20", "p_month": "2026-12",
        "p_user_limit": 150, "p_global_limit": 18000,
    }


def test_counter_failure_fails_closed():
    with pytest.raises(usage.BudgetUnavailable):
        usage.reserve_user_call(_DB(RuntimeError("function missing")), "u1", 150, 18000)
    with pytest.raises(usage.BudgetUnavailable):
        usage.reserve_user_call(_DB(None), "u1", 150, 18000)


# ── the two routes that spend TomTom calls ────────────────────────────────

def _settings():
    return SimpleNamespace(traffic_enabled=True, tomtom_api_key="k",
                           tomtom_monthly_limit=18000, tomtom_user_daily_limit=150)


class _Q:
    def __init__(self, rows):
        self.rows = rows

    def select(self, *_a, **_k): return self
    def eq(self, *_a, **_k): return self

    def execute(self):
        return SimpleNamespace(data=self.rows)


class _PlanDB:
    def __init__(self):
        self.t = {
            "calendar_events": [{
                "id": EID, "title": "t", "category_id": None, "buffer_override_minutes": None,
                "lat": 18.55, "lng": 73.86, "is_all_day": False, "travel_mode": "car",
                "start_time": "2026-12-20T12:00:00+00:00",
            }],
            "users": [{"home_lat": 18.52, "home_lng": 73.85, "default_buffer_minutes": 10,
                       "last_lat": None, "last_lng": None, "last_location_at": None,
                       "default_travel_mode": "car"}],
        }

    def table(self, name):
        return _Q(self.t.get(name, []))


def _plan(monkeypatch, outcome):
    monkeypatch.setattr(dispatch, "get_service_client", lambda: _PlanDB())
    monkeypatch.setattr(dispatch.usage, "reserve_user_call", lambda *_a, **_k: outcome)
    called = []

    async def fetch(*_a, **_k):
        called.append(1)
        return []

    with pytest.raises(HTTPException) as err:
        asyncio.run(dispatch._build_plan("u1", EID, _settings(), fetch=fetch))
    return err.value, called


def test_plan_reports_the_daily_limit_as_429(monkeypatch):
    err, called = _plan(monkeypatch, usage.USER_LIMIT)
    assert err.status_code == 429
    assert err.detail["code"] == "daily_traffic_limit"
    assert called == []          # no TomTom call was made


def test_plan_keeps_the_monthly_budget_reply(monkeypatch):
    err, called = _plan(monkeypatch, usage.GLOBAL_LIMIT)
    assert err.status_code == 503
    assert err.detail["code"] == "traffic_quota"
    assert called == []


def test_address_search_falls_back_to_the_free_geocoder(monkeypatch):
    monkeypatch.setattr(places.usage, "reserve_user_call", lambda *_a, **_k: usage.USER_LIMIT)
    assert asyncio.run(places._tomtom_search("pune", _settings(), None, "u1")) is None
