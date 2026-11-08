import asyncio
import re
from datetime import datetime, timedelta, timezone
from types import SimpleNamespace
from app.api import dispatch


class _Q:
    """Records the one UPDATE the route sends. A select would be a read-then-write race, so there is none."""
    def __init__(self, db): self.db, self.filters = db, []
    def update(self, p): self.db.updates.append(p); self.db.last = self; return self
    def eq(self, *a): self.filters.append(("eq", a)); return self
    def or_(self, f): self.filters.append(("or", f)); return self
    def execute(self): return SimpleNamespace(data=[])
    def __getattr__(self, name): raise AssertionError(f"unexpected call: {name}")


class _DB:
    def __init__(self): self.updates, self.last = [], None
    def table(self, n):
        assert n == "users"
        return _Q(self)


def _post(monkeypatch, age_s=0, lat=18.5, lng=73.8):
    db = _DB()
    monkeypatch.setattr(dispatch, "get_service_client", lambda: db)
    asyncio.run(dispatch.update_location({"sub": "u1"}, lat=lat, lng=lng, age_s=age_s))
    return db


def _stamp(db):
    return datetime.strptime(db.updates[0]["last_location_at"], "%Y-%m-%dT%H:%M:%SZ").replace(tzinfo=timezone.utc)


def test_fix_time_is_arrival_minus_age(monkeypatch):
    db = _post(monkeypatch, age_s=300)
    age = (datetime.now(timezone.utc) - _stamp(db)).total_seconds()
    assert 299 <= age <= 306


def test_no_age_means_just_now(monkeypatch):
    db = _post(monkeypatch, age_s=0)
    assert (datetime.now(timezone.utc) - _stamp(db)).total_seconds() < 6


def test_a_fix_past_the_freshness_window_is_ignored(monkeypatch):
    assert _post(monkeypatch, age_s=dispatch.MAX_FIX_AGE_S).updates == []


def test_the_update_only_applies_to_this_user_and_only_when_newer(monkeypatch):
    db = _post(monkeypatch, age_s=120)
    stamp = db.updates[0]["last_location_at"]
    kinds = dict((k, v) for k, v in db.last.filters)
    assert kinds["eq"] == ("id", "u1")
    # the condition travels inside the same UPDATE, so it is checked under the row lock
    assert kinds["or"] == f"last_location_at.is.null,last_location_at.lt.{stamp}"
    assert re.fullmatch(r"\d{4}-\d\d-\d\dT\d\d:\d\d:\d\dZ", stamp)


def test_the_stored_stamp_round_trips_through_the_origin_rule_parser(monkeypatch):
    db = _post(monkeypatch, age_s=60)
    parsed = dispatch._parse_dt(db.updates[0]["last_location_at"])
    assert (datetime.now(timezone.utc) - parsed) < timedelta(seconds=70)
