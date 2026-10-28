import asyncio
from datetime import datetime, timezone
import pytest
from app.api import dispatch
from app.models.waypoint import DispatchPlan, RouteSummary

LINE = [(18.52, 73.85), (18.53, 73.86), (18.54, 73.87)]


def _route(label):
    return RouteSummary(label=label, distance_m=1000, travel_minutes=10, free_flow_minutes=8,
                        traffic_delay_minutes=2, congested=False, polyline=list(LINE), maps_url="https://maps.example/x")


def _plan(n, with_alt=True):
    t = datetime(2026, 10, 27, 9, 0, tzinfo=timezone.utc)
    return DispatchPlan(event_id="00000000-0000-0000-0000-00000000000%d" % (n % 10), title="t", event_start=t, origin="home",
                        buffer_minutes=5, leave_at=t, state="upcoming", usual=_route("usual"),
                        alternative=_route("alt") if with_alt else None, message="m", computed_at=t)


class _Q:
    def __init__(self, rows):
        self.rows = rows
    def select(self, *_a, **_k): return self
    def eq(self, *_a, **_k): return self
    def execute(self):
        class R: pass
        r = R(); r.data = self.rows; return r


class FakeDB:
    def __init__(self):
        self.t = {
            "calendar_events": [{"id": "e1", "location": "VIT", "category_id": None}],
            "users": [{"id": "u1", "home_lat": 18.52, "home_lng": 73.85}],
        }
    def table(self, name): return _Q(self.t.get(name, []))


@pytest.fixture
def setup(monkeypatch):
    db = FakeDB()
    calls = {"n": 0, "polyline_args": []}
    async def fake_build(user_id, event_id, settings, polyline=False, origin_mode="auto", db=None, fetch=dispatch.fetch_routes, now=None):
        calls["n"] += 1
        await asyncio.sleep(0.05)
        calls["polyline_args"].append(polyline)
        return _plan(calls["n"])
    monkeypatch.setattr(dispatch, "_build_plan", fake_build)
    dispatch._PLAN_CACHE.clear(); dispatch._PLAN_LOCKS.clear()
    return db, calls


def run(db, uid="u1", eid="e1", polyline=False, origin_mode="auto"):
    return asyncio.run(dispatch.build_plan(uid, eid, None, db=db, polyline=polyline, origin_mode=origin_mode))


def test_same_inputs_reuse(setup):
    db, calls = setup
    run(db); run(db)
    assert calls["n"] == 1


def test_polyline_false_then_true_is_one_fetch(setup):
    db, calls = setup
    plain = run(db, polyline=False)
    full = run(db, polyline=True)
    assert calls["n"] == 1
    assert plain.usual.polyline == [] and plain.alternative.polyline == []
    assert len(full.usual.polyline) == 3 and len(full.alternative.polyline) == 3


def test_polyline_true_then_false_is_one_fetch(setup):
    db, calls = setup
    full = run(db, polyline=True)
    plain = run(db, polyline=False)
    assert calls["n"] == 1
    assert len(full.usual.polyline) == 3 and plain.usual.polyline == []


def test_stripping_does_not_change_cached_geometry(setup):
    db, calls = setup
    run(db, polyline=False)
    run(db, polyline=False)
    full = run(db, polyline=True)
    assert len(full.usual.polyline) == 3 and len(full.alternative.polyline) == 3
    assert calls["n"] == 1


def test_stored_plan_is_built_with_geometry(setup):
    db, calls = setup
    run(db, polyline=False)
    assert calls["polyline_args"] == [True]


def test_no_alternative_plan_works_without_geometry(setup, monkeypatch):
    db, calls = setup
    async def fake_build(user_id, event_id, settings, polyline=False, origin_mode="auto", db=None, fetch=dispatch.fetch_routes, now=None):
        calls["n"] += 1
        return _plan(1, with_alt=False)
    monkeypatch.setattr(dispatch, "_build_plan", fake_build)
    p = run(db, polyline=False)
    assert p.alternative is None and p.usual.polyline == []


def test_concurrent_mixed_polyline_share_one_fetch(setup):
    db, calls = setup
    async def go():
        return await asyncio.gather(
            *[dispatch.build_plan("u1", "e1", None, db=db, polyline=(i % 2 == 0)) for i in range(6)])
    out = asyncio.run(go())
    assert calls["n"] == 1
    assert [bool(p.usual.polyline) for p in out] == [True, False] * 3


def test_different_event_is_separate_fetch(setup):
    db, calls = setup
    run(db, eid="e1")
    run(db, eid="e2")
    assert calls["n"] == 2


def _fresh_phone(db, lat=18.60):
    db.t["users"][0].update({"last_lat": lat, "last_lng": 73.90,
                             "last_location_at": datetime.now(timezone.utc).isoformat()})


def test_home_mode_ignores_fresh_phone_and_is_not_invalidated_by_it(setup):
    db, calls = setup
    _fresh_phone(db, 18.60)
    run(db, origin_mode="home")
    _fresh_phone(db, 18.70)          # phone moves: a home plan must not change
    run(db, origin_mode="home")
    assert calls["n"] == 1


def test_auto_with_fresh_phone_is_separate_from_home(setup):
    db, calls = setup
    _fresh_phone(db, 18.60)
    run(db, origin_mode="auto")
    run(db, origin_mode="home")
    assert calls["n"] == 2


def test_auto_without_fresh_phone_shares_the_home_plan(setup):
    db, calls = setup
    run(db, origin_mode="auto")
    run(db, origin_mode="home")
    assert calls["n"] == 1


def test_auto_phone_move_still_recomputes(setup):
    db, calls = setup
    _fresh_phone(db, 18.60)
    run(db, origin_mode="auto")
    _fresh_phone(db, 18.70)
    run(db, origin_mode="auto")
    assert calls["n"] == 2


def test_home_edit_invalidates_home_mode(setup):
    db, calls = setup
    run(db, origin_mode="home")
    db.t["users"][0]["home_lat"] = 18.61
    run(db, origin_mode="home")
    assert calls["n"] == 2

def test_event_location_edit_recomputes(setup):
    db, calls = setup
    run(db)
    db.t["calendar_events"][0]["location"] = "Airport"
    run(db)
    assert calls["n"] == 2


def test_home_edit_recomputes(setup):
    db, calls = setup
    run(db)
    db.t["users"][0]["home_lat"] = 18.60
    run(db)
    assert calls["n"] == 2


def test_concurrent_share_one_fetch(setup):
    db, calls = setup
    async def go():
        return await asyncio.gather(*[dispatch.build_plan("u1", "e1", None, db=db) for _ in range(5)])
    asyncio.run(go())
    assert calls["n"] == 1
