"""
app/core/idempotency.py - duplicate-submit protection for create endpoints.

Scope: one process. The check-and-register step has no await in it, so two
concurrent requests with the same (user, scope, key) cannot both run the
handler: the second one waits for the first one's result. Entries expire after
24 hours and the table is lost on restart (a retry after a restart can create a
second row). A key is never shared between users, and the same key with a
different payload is rejected.
"""
import asyncio
import hashlib
import json
import time
from collections import OrderedDict


import os
import sqlite3
from pathlib import Path

from fastapi import HTTPException
from fastapi.encoders import jsonable_encoder

_TTL_SECONDS = 24 * 3600
_MAX_ENTRIES = 2000
_WAIT_S = 15  # how long a duplicate waits for the first request to finish
_DB_PATH = Path(os.environ.get("WAYPOINT_IDEMPOTENCY_DB") or Path.home() / ".waypoint" / "idempotency.sqlite3")
_store: "OrderedDict[tuple[str, str, str], tuple[str, object]]" = OrderedDict()  # finished results, this process


def _db():
    _DB_PATH.parent.mkdir(parents=True, exist_ok=True)
    con = sqlite3.connect(str(_DB_PATH), timeout=5)
    con.execute(
        "CREATE TABLE IF NOT EXISTS claims (user_id TEXT, scope TEXT, key TEXT, fp TEXT, "
        "result TEXT, state TEXT, at REAL, PRIMARY KEY (user_id, scope, key))"
    )
    return con


def _claim(k, fp):
    """Atomically claim (user, scope, key). The primary key makes the insert the lock, across processes too.
    Returns ("mine", None), ("done", result) or ("wait", None)."""
    con = _db()
    try:
        now = time.time()
        con.execute("DELETE FROM claims WHERE state='done' AND at < ?", (now - _TTL_SECONDS,))  # pending claims never expire
        cur = con.execute("INSERT OR IGNORE INTO claims VALUES (?,?,?,?,NULL,'pending',?)", (*k, fp, now))
        con.commit()
        if cur.rowcount == 1:
            return "mine", None
        row = con.execute("SELECT fp, result, state, at FROM claims WHERE user_id=? AND scope=? AND key=?", k).fetchone()
        if row is None:
            return "wait", None
        if row[0] != fp:
            raise HTTPException(422, "Idempotency-Key was already used for a different request.")
        if row[2] == "done":
            return "done", json.loads(row[1])
        return "wait", None
    finally:
        con.close()


def _finish(k, result) -> None:
    con = _db()
    try:
        con.execute(
            "UPDATE claims SET state='done', result=? WHERE user_id=? AND scope=? AND key=?",
            (json.dumps(jsonable_encoder(result)), *k),
        )
        con.commit()
    finally:
        con.close()


def _release(k) -> None:
    try:
        con = _db()
        try:
            con.execute("DELETE FROM claims WHERE user_id=? AND scope=? AND key=? AND state='pending'", k)
            con.commit()
        finally:
            con.close()
    except Exception:
        pass


def _purge() -> None:
    while len(_store) > _MAX_ENTRIES:
        _store.popitem(last=False)


async def run_once(user_id: str, scope: str, key: str | None, payload: dict, handler):
    """Run handler once per (user, scope, key). No key: run normally.
    The claim lives in SQLite, so it holds across restarts and across processes. If the claim
    cannot be recorded the request fails with 503 instead of running unprotected."""
    if not key:
        return await handler()
    fp = hashlib.sha256(json.dumps(payload, sort_keys=True, default=str).encode()).hexdigest()
    k = (user_id, scope, key)
    entry = _store.get(k)
    if entry is not None:
        if entry[0] != fp:
            raise HTTPException(422, "Idempotency-Key was already used for a different request.")
        return entry[1]
    deadline = time.monotonic() + _WAIT_S
    while True:
        try:
            state, saved = _claim(k, fp)
        except HTTPException:
            raise
        except Exception:
            raise HTTPException(503, "Could not record this request safely. Please try again.")
        if state == "mine":
            break
        if state == "done":
            return saved
        if time.monotonic() > deadline:
            raise HTTPException(409, "An earlier attempt with this key has no recorded result yet. It is not run again automatically.")
        await asyncio.sleep(0.25)
    try:
        result = await handler()
    except BaseException:
        _release(k)
        raise
    try:
        _finish(k, result)
    except Exception:
        pass  # created but not recorded: the claim stays pending, so a retry gets 409 and is never re-run
    _store[k] = (fp, result)
    _purge()
    return result
