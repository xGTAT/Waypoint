"""Cross-user access: user B must never read or change user A's rows, even with A's ids.

Uses an in-memory stand-in for the Supabase service client (which bypasses RLS), so these tests
prove the route code itself filters every query by the caller's id.
"""
import os
import pytest

for k in ("SUPABASE_URL", "SUPABASE_ANON_KEY", "SUPABASE_SERVICE_ROLE_KEY", "SUPABASE_JWT_SECRET",
          "GOOGLE_CLIENT_ID", "GOOGLE_CLIENT_SECRET"):
    os.environ.setdefault(k, "test")
os.environ.setdefault("ENCRYPTION_KEY", "00" * 32)

from fastapi.testclient import TestClient  # noqa: E402

import main  # noqa: E402
from app.core.security import get_current_user  # noqa: E402
from app.api import calendar, places, preferences, dispatch, auth  # noqa: E402

A, B = "user-a", "user-b"
EV_A = "11111111-1111-1111-1111-111111111111"
PL_A = "22222222-2222-2222-2222-222222222222"


class Res:
    def __init__(self, data): self.data = data


class Q:
    def __init__(self, db, name):
        self.db, self.name, self.filters, self.op, self.payload = db, name, [], "select", None
    def select(self, *_): return self
    def eq(self, c, v): self.filters.append(lambda r: str(r.get(c)) == str(v)); return self
    def in_(self, c, vs): vs = [str(v) for v in vs]; self.filters.append(lambda r: str(r.get(c)) in vs); return self
    def gte(self, *_): return self
    def lt(self, *_): return self
    def is_(self, *_): return self
    def order(self, *_): return self
    def update(self, p): self.op, self.payload = "update", p; return self
    def delete(self): self.op = "delete"; return self
    def insert(self, p): self.op, self.payload = "insert", p; return self
    def execute(self):
        rows = self.db.t[self.name]
        hit = [r for r in rows if all(f(r) for f in self.filters)]
        if self.op == "select": return Res([dict(r) for r in hit])
        if self.op == "update":
            for r in hit: r.update(self.payload)
            return Res([dict(r) for r in hit])
        if self.op == "delete":
            for r in hit: rows.remove(r)
            return Res([])
        row = {"id": 8 if self.name == "event_categories" else "33333333-3333-3333-3333-333333333333", "is_default": False, **self.payload}
        rows.append(row)
        return Res([dict(row)])


class DB:
    def __init__(self):
        self.t = {
            "calendar_events": [{"id": EV_A, "user_id": A, "title": "A secret", "lat": 1.0, "lng": 1.0,
                                 "place_id": None, "buffer_override_minutes": None,
                                 "start_time": "2026-10-24T09:00:00+00:00", "category_id": None}],
            "places": [{"id": PL_A, "user_id": A, "name": "A home", "address": None, "lat": 2.0, "lng": 2.0}],
            "event_categories": [{"id": 7, "user_id": A, "name": "Work", "buffer_minutes": 10, "is_default": False}],
            "users": [{"id": A, "home_lat": 5.0, "home_lng": 5.0}, {"id": B}],
        }
    def table(self, name): return Q(self, name)


@pytest.fixture
def client(monkeypatch):
    db = DB()
    for m in (calendar, places, preferences, dispatch, auth):
        monkeypatch.setattr(m, "get_service_client", lambda db=db: db)
    main.app.dependency_overrides[get_current_user] = lambda: {"sub": B, "email": "b@example.test"}
    yield TestClient(main.app), db
    main.app.dependency_overrides.clear()


def test_b_cannot_read_a_rows(client):
    c, _ = client
    assert c.get("/places").json() == []
    assert c.get("/preferences/categories").json() == []
    assert c.get("/calendar/range").json() == []


def test_b_cannot_modify_a_event(client):
    c, db = client
    r = c.put(f"/calendar/events/{EV_A}/buffer", json={"buffer_override_minutes": 99})
    assert r.status_code == 404
    r = c.put(f"/calendar/events/{EV_A}/location", json={"lat": 9.0, "lng": 9.0})
    assert r.status_code == 404
    assert db.t["calendar_events"][0]["buffer_override_minutes"] is None
    assert db.t["calendar_events"][0]["lat"] == 1.0


def test_b_cannot_use_a_place_on_own_or_a_events(client):
    c, db = client
    db.t["calendar_events"].append({"id": "44444444-4444-4444-4444-444444444444", "user_id": B, "title": "B", "lat": None, "lng": None})
    r = c.put("/calendar/events/44444444-4444-4444-4444-444444444444/location", json={"place_id": PL_A})
    assert r.status_code == 404
    r = c.post("/calendar/events/assign-place", json={"place_id": PL_A, "event_ids": [EV_A]})
    assert r.status_code == 404
    assert db.t["calendar_events"][0]["place_id"] is None


def test_bulk_assign_only_touches_callers_events(client):
    c, db = client
    db.t["places"].append({"id": "55555555-5555-5555-5555-555555555555", "user_id": B, "name": "B place", "lat": 3.0, "lng": 3.0})
    r = c.post("/calendar/events/assign-place", json={"place_id": "55555555-5555-5555-5555-555555555555", "event_ids": [EV_A]})
    assert r.status_code == 200 and r.json()["updated"] == 0
    assert db.t["calendar_events"][0]["lat"] == 1.0


def test_b_cannot_delete_a_place_or_category(client):
    c, db = client
    assert c.delete(f"/places/{PL_A}").status_code == 204
    assert len(db.t["places"]) == 1
    assert c.delete("/preferences/categories/7").status_code == 404
    assert c.patch("/preferences/categories/7", json={"buffer_minutes": 1}).status_code == 404
    assert db.t["event_categories"][0]["buffer_minutes"] == 10


def test_inserts_use_callers_id_even_if_body_claims_another(client):
    c, db = client
    r = c.post("/places", json={"name": "x", "lat": 1, "lng": 1, "user_id": A})
    assert r.status_code == 201
    assert db.t["places"][-1]["user_id"] == B
    r = c.post("/preferences/categories", json={"name": "y", "buffer_minutes": 5, "user_id": A})
    assert r.status_code == 201
    assert db.t["event_categories"][-1]["user_id"] == B


def test_profile_writes_only_own_row(client):
    c, db = client
    c.put("/profile/home", json={"name": "h", "address": None, "lat": 7.0, "lng": 7.0})
    c.put("/profile/buffer", json={"default_buffer_minutes": 42})
    assert db.t["users"][0].get("home_lat") == 5.0 and "default_buffer_minutes" not in db.t["users"][0]
    assert db.t["users"][1]["home_lat"] == 7.0


def test_dispatch_plan_for_another_users_event_is_404(client):
    c, _ = client
    assert c.get(f"/dispatch/plan/{EV_A}").status_code == 404


def test_save_google_token_only_writes_own_row(client):
    c, db = client
    c.post("/auth/save-google-token", json={"provider_refresh_token": "tok"})
    assert "google_cal_token" not in db.t["users"][0]
    assert "google_cal_token" in db.t["users"][1]


def test_every_route_except_health_requires_a_token():
    main.app.dependency_overrides.clear()
    c = TestClient(main.app)
    open_routes = []
    for r in main.app.routes:
        methods = getattr(r, "methods", None)
        if not methods or r.path in ("/openapi.json", "/docs", "/docs/oauth2-redirect", "/redoc", "/health"):
            continue
        for m in methods:
            path = r.path.replace("{event_id}", EV_A).replace("{place_id}", PL_A).replace("{category_id}", "1")
            resp = c.request(m, path)
            if resp.status_code not in (401, 403):
                open_routes.append((m, r.path, resp.status_code))
    assert open_routes == []


def test_failed_auth_logs_no_token(monkeypatch, capsys, caplog):
    from app.core import security

    secret = "eyJSECRET.TOKEN.VALUE"
    class Boom:
        class auth:
            @staticmethod
            def get_user(t): raise RuntimeError(f"bad token {t}")
    monkeypatch.setattr(security, "get_service_client", lambda: Boom())
    main.app.dependency_overrides.clear()
    r = TestClient(main.app).get("/places", headers={"Authorization": f"Bearer {secret}"})
    assert r.status_code == 401
    assert secret not in r.text
    out = capsys.readouterr()
    assert secret not in out.out + out.err + caplog.text


def test_clear_event_location_only_own_event(client):
    c, db = client
    r = c.delete(f"/calendar/events/{EV_A}/location")
    assert r.status_code == 404
    assert db.t["calendar_events"][0]["lat"] == 1.0
    db.t["calendar_events"].append({"id": "66666666-6666-6666-6666-666666666666", "user_id": B, "title": "B", "lat": 4.0, "lng": 4.0, "place_id": PL_A, "location_name": "x", "location_source": "user", "buffer_override_minutes": 15})
    r = c.delete("/calendar/events/66666666-6666-6666-6666-666666666666/location")
    assert r.status_code == 200
    row = db.t["calendar_events"][-1]
    assert row["lat"] is None and row["place_id"] is None and row["location_name"] is None and row["location_source"] == "cleared"
    assert row["buffer_override_minutes"] == 15