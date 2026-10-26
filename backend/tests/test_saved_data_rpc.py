import pytest
from app.services import saved_data


class FakeDB:
    def __init__(self, fail=False):
        self.calls, self.fail = [], fail

    def rpc(self, name, params):
        self.calls.append((name, params))
        outer = self

        class Q:
            def execute(self):
                if outer.fail:
                    raise RuntimeError("secret db detail")
        return Q()


def test_off_by_default(monkeypatch):
    monkeypatch.delenv("SAVED_DATA_RPC_ENABLED", raising=False)
    db = FakeDB()
    with pytest.raises(saved_data.CapabilityOff):
        saved_data.delete_saved_data_atomic(db, "u1")
    assert db.calls == []


def test_enabled_calls_rpc_with_user_id(monkeypatch):
    monkeypatch.setenv("SAVED_DATA_RPC_ENABLED", "true")
    db = FakeDB()
    saved_data.delete_saved_data_atomic(db, "u1")
    assert db.calls == [("delete_saved_data", {"p_user_id": "u1"})]


def test_failure_propagates_without_extra_calls(monkeypatch):
    monkeypatch.setenv("SAVED_DATA_RPC_ENABLED", "true")
    db = FakeDB(fail=True)
    with pytest.raises(RuntimeError):
        saved_data.delete_saved_data_atomic(db, "u1")
    assert len(db.calls) == 1
