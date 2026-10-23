from datetime import datetime, timedelta, timezone

from app.services import dispatch as d


def R(i, travel, free, delay):
    return d.RouteOption(i, f"r{i}", 1000, travel, free, delay, [])


def test_buffer_priority():
    assert d.resolve_buffer(5, 20, 10) == 5
    assert d.resolve_buffer(None, 20, 10) == 20
    assert d.resolve_buffer(None, None, 15) == 15
    assert d.resolve_buffer(None, None, None) == d.DEFAULT_BUFFER_MINUTES
    assert d.resolve_buffer(0, 20, 10) == 0  # zero is a real choice


def test_leave_at_has_no_hidden_margin():
    start = datetime(2026, 10, 24, 9, 0, tzinfo=timezone.utc)
    assert d.leave_at(start, 25 * 60, 10) == start - timedelta(minutes=35)


def test_congestion_and_alternative():
    usual = R(0, 2400, 1500, 900)    # 60% delay
    fast = R(1, 1800, 1700, 100)
    assert d.is_congested(usual)
    assert d.pick_alternative([usual, fast]) is fast


def test_no_alternative_when_not_congested_or_saving_small():
    clear = R(0, 1500, 1450, 50)
    assert d.pick_alternative([clear, R(1, 1000, 1000, 0)]) is None
    usual = R(0, 2000, 1500, 500)
    assert d.pick_alternative([usual, R(1, 1900, 1800, 100)]) is None  # saves only 100 s
    assert d.pick_alternative([usual]) is None


def test_alert_state():
    leave = datetime(2026, 10, 24, 9, 0, tzinfo=timezone.utc)
    assert d.alert_state(leave + timedelta(minutes=1), leave) == "late"
    assert d.alert_state(leave - timedelta(minutes=3), leave) == "now"
    assert d.alert_state(leave - timedelta(minutes=30), leave) == "upcoming"


def test_buffer_source():
    from app.services import dispatch as d

    assert d.buffer_source(5, 10) == "event"
    assert d.buffer_source(None, 10) == "category"
    assert d.buffer_source(None, None) == "general"


def test_budget_guard_fails_closed():
    import pytest
    from app.services import usage

    class Res:
        def __init__(self, data): self.data = data

    class Rpc:
        def __init__(self, out): self.out = out
        def execute(self):
            if isinstance(self.out, Exception): raise self.out
            return Res(self.out)

    class DB:
        def __init__(self, out): self.out = out
        def rpc(self, name, args):
            assert name == "reserve_tomtom_call" and args["p_limit"] == 10
            return Rpc(self.out)

    assert usage.reserve_call(DB(True), 10) is True
    assert usage.reserve_call(DB(False), 10) is False
    with pytest.raises(usage.BudgetUnavailable):
        usage.reserve_call(DB(RuntimeError("table missing")), 10)
    with pytest.raises(usage.BudgetUnavailable):
        usage.reserve_call(DB(None), 10)
