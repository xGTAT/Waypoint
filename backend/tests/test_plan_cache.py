import asyncio
import pytest
from app.api import dispatch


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
    calls = {"n": 0}
    async def fake_build(user_id, event_id, settings, polyline=False, db=None, fetch=dispatch.fetch_routes, now=None):
        calls["n"] += 1
        await asyncio.sleep(0.05)
        return {"n": calls["n"]}
    monkeypatch.setattr(dispatch, "_build_plan", fake_build)
    dispatch._PLAN_CACHE.clear(); dispatch._PLAN_LOCKS.clear()
    return db, calls


def run(db, uid="u1", eid="e1"):
    return asyncio.run(dispatch.build_plan(uid, eid, None, db=db))


def test_same_inputs_reuse(setup):
    db, calls = setup
    run(db); run(db)
    assert calls["n"] == 1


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
