import asyncio

import pytest
from fastapi import HTTPException

from app.core import idempotency as idem


def _run(coro):
    return asyncio.run(coro)


def test_same_key_runs_once_and_returns_same_result():
    idem._store.clear()
    calls = []

    async def handler():
        calls.append(1)
        await asyncio.sleep(0.01)
        return {"id": len(calls)}

    async def go():
        return await asyncio.gather(
            *[idem.run_once("u1", "places", "k1", {"n": "a"}, handler) for _ in range(5)]
        )

    out = _run(go())
    assert len(calls) == 1
    assert all(o == {"id": 1} for o in out)


def test_new_key_runs_again_and_other_user_is_separate():
    idem._store.clear()
    calls = []

    async def handler():
        calls.append(1)
        return len(calls)

    async def go():
        a = await idem.run_once("u1", "places", "k1", {"n": "a"}, handler)
        b = await idem.run_once("u1", "places", "k2", {"n": "a"}, handler)
        c = await idem.run_once("u2", "places", "k1", {"n": "a"}, handler)
        return a, b, c

    assert _run(go()) == (1, 2, 3)


def test_same_key_different_payload_rejected():
    idem._store.clear()

    async def handler():
        return 1

    async def go():
        await idem.run_once("u1", "places", "k1", {"n": "a"}, handler)
        await idem.run_once("u1", "places", "k1", {"n": "b"}, handler)

    with pytest.raises(HTTPException) as e:
        _run(go())
    assert e.value.status_code == 422


def test_failed_attempt_can_be_retried_with_same_key():
    idem._store.clear()
    state = {"n": 0}

    async def handler():
        state["n"] += 1
        if state["n"] == 1:
            raise RuntimeError("boom")
        return "ok"

    async def go():
        with pytest.raises(RuntimeError):
            await idem.run_once("u1", "places", "k1", {"n": "a"}, handler)
        return await idem.run_once("u1", "places", "k1", {"n": "a"}, handler)

    assert _run(go()) == "ok"

def test_same_key_survives_a_restart():
    idem._store.clear()
    calls = []

    async def handler():
        calls.append(1)
        return {"id": len(calls)}

    first = _run(idem.run_once("u1", "places", "k9", {"n": "a"}, handler))
    idem._store.clear()  # what a process restart does to the in-memory record
    second = _run(idem.run_once("u1", "places", "k9", {"n": "a"}, handler))
    assert len(calls) == 1 and first == second == {"id": 1}
    with pytest.raises(HTTPException):
        _run(idem.run_once("u1", "places", "k9", {"n": "b"}, handler))

def test_pending_claim_from_another_process_is_not_run_twice(monkeypatch):
    import time as _t
    monkeypatch.setattr(idem, "_WAIT_S", 0.3)
    idem._store.clear()
    fp = __import__("hashlib").sha256(__import__("json").dumps({"n": "a"}, sort_keys=True).encode()).hexdigest()
    assert idem._claim(("u1", "places", "kp"), fp) == ("mine", None)  # another process holds it
    calls = []

    async def handler():
        calls.append(1)
        return 1

    with pytest.raises(HTTPException) as e:
        _run(idem.run_once("u1", "places", "kp", {"n": "a"}, handler))
    assert e.value.status_code == 409 and calls == []


def test_unwritable_store_fails_closed(monkeypatch, tmp_path):
    blocker = tmp_path / "file"
    blocker.write_text("x")
    monkeypatch.setattr(idem, "_DB_PATH", blocker / "sub" / "i.sqlite3")
    idem._store.clear()
    calls = []

    async def handler():
        calls.append(1)
        return 1

    with pytest.raises(HTTPException) as e:
        _run(idem.run_once("u1", "places", "kf", {"n": "a"}, handler))
    assert e.value.status_code == 503 and calls == []


def test_crash_after_create_before_finish_is_never_rerun(monkeypatch):
    import hashlib, json, sqlite3
    monkeypatch.setattr(idem, "_WAIT_S", 0.3)
    idem._store.clear()
    fp = hashlib.sha256(json.dumps({"n": "a"}, sort_keys=True).encode()).hexdigest()
    assert idem._claim(("u1", "places", "kc"), fp) == ("mine", None)  # handler ran, process died before _finish
    con = idem._db()
    con.execute("UPDATE claims SET at = at - 3600")  # an hour old, still inside the 24 h record
    con.commit()
    con.close()
    calls = []

    async def handler():
        calls.append(1)
        return 1

    with pytest.raises(HTTPException) as e:
        _run(idem.run_once("u1", "places", "kc", {"n": "a"}, handler))
    assert e.value.status_code == 409 and calls == []

def test_pending_claim_older_than_24h_is_still_not_rerun(monkeypatch):
    import hashlib, json
    monkeypatch.setattr(idem, "_WAIT_S", 0.3)
    idem._store.clear()
    fp = hashlib.sha256(json.dumps({"n": "a"}, sort_keys=True).encode()).hexdigest()
    assert idem._claim(("u1", "places", "ko"), fp) == ("mine", None)
    con = idem._db()
    con.execute("UPDATE claims SET at = at - 200000")  # older than the 24 h record
    con.commit()
    con.close()
    calls = []

    async def handler():
        calls.append(1)
        return 1

    with pytest.raises(HTTPException) as e:
        _run(idem.run_once("u1", "places", "ko", {"n": "a"}, handler))
    assert e.value.status_code == 409 and calls == []


def test_finished_claim_expires_after_24h(monkeypatch):
    idem._store.clear()
    calls = []

    async def handler():
        calls.append(1)
        return len(calls)

    _run(idem.run_once("u1", "places", "kx", {"n": "a"}, handler))
    idem._store.clear()
    con = idem._db()
    con.execute("UPDATE claims SET at = at - 200000")
    con.commit()
    con.close()
    assert _run(idem.run_once("u1", "places", "kx", {"n": "a"}, handler)) == 2