"""
app/core/selfcheck.py — proves the Supabase service key works, without ever taking the
service down.

Why this exists: on 2026-12-20 the backend started fine and answered /health while every
database call raised `SupabaseException: Invalid API key`. supabase-py 2.5.0 rejected the
new-format sb_secret_ key inside create_client(), before any network call, and /health never
touched Supabase — so the deploy log said nothing while the app was broken for its only user.
His phone found out instead.

What it does: builds the service client and runs one real query against the project. Building
the client alone is not enough — the failure above is a client that builds and a call that
fails — so the check has to talk to the server and get a real answer back.

Rules it follows:
  - It never stops the app. Every failure is caught, logged at ERROR with the greppable
    "SUPABASE_SELFCHECK" prefix, and startup continues. A check that exits at boot would turn
    a Supabase blip into a Render restart loop, which is worse than the problem it reports.
  - It never makes /health slow or failing. /health keeps returning 200 and reads a cached
    result; a fresh probe runs at most once every CACHE_TTL_SECONDS, and one probe is capped
    at PROBE_TIMEOUT_SECONDS so a hanging project cannot pile up requests.
  - It does not run in tests: conftest sets SUPABASE_SELF_CHECK=false, so the suite never
    reaches a real project.
"""

import logging
import threading
import time

from app.core.config import get_settings
from app.core.database import get_service_client

log = logging.getLogger("waypoint.selfcheck")
# uvicorn configures its own loggers and leaves the root logger alone, so a module logger's
# INFO line would otherwise be dropped and only ERROR would survive. Attach a plain stderr
# handler when nothing else handles logs, so the boot line lands in Render's log too.
log.setLevel(logging.INFO)
if not log.handlers and not logging.getLogger().handlers:
    _handler = logging.StreamHandler()
    _handler.setFormatter(logging.Formatter("%(levelname)s:     %(message)s"))
    log.addHandler(_handler)

# Table used for the probe. `users` is the table every authenticated request reads, so a 200
# here means the key can read what the app actually needs. One row, one column.
PROBE_TABLE = "users"
# A single probe may not take longer than this, however the network behaves.
PROBE_TIMEOUT_SECONDS = 5.0
# How long a result is reused before /health probes again. Short, so the field tracks reality
# within half a minute; long enough that Render's 5-second probe does not hammer Supabase.
CACHE_TTL_SECONDS = 30.0

_lock = threading.Lock()
_state = {
    "ok": None,          # None until the first probe answers
    "detail": "not checked yet",
    "checked_at": 0.0,   # time.monotonic() of the last completed probe
    "running": False,    # a probe is in flight
}


def reset() -> None:
    """Forget the cached result. Used by tests."""
    with _lock:
        _state.update(ok=None, detail="not checked yet", checked_at=0.0, running=False)


def _enabled() -> bool:
    return bool(get_settings().supabase_self_check)


def _probe() -> tuple[bool, str]:
    """Build the service client and make one cheap real call against the project."""
    client = get_service_client()
    result = client.table(PROBE_TABLE).select("id").limit(1).execute()
    rows = getattr(result, "data", None) or []
    return True, f"{PROBE_TABLE} select ok, {len(rows)} row(s)"


def _probe_with_timeout() -> tuple[bool, str]:
    """Run _probe() in a worker thread and give up on it after PROBE_TIMEOUT_SECONDS."""
    box: dict[str, tuple[bool, str]] = {}

    def _target() -> None:
        try:
            box["result"] = _probe()
        except Exception as exc:  # noqa: BLE001 - the point is to report any failure
            box["result"] = (False, f"{type(exc).__name__}: {exc}")

    thread = threading.Thread(target=_target, name="supabase-selfcheck", daemon=True)
    thread.start()
    thread.join(PROBE_TIMEOUT_SECONDS)
    if "result" in box:
        return box["result"]
    return False, f"no answer within {PROBE_TIMEOUT_SECONDS:.0f}s"


def check(force: bool = False) -> bool:
    """True when the service key was accepted. Cached for CACHE_TTL_SECONDS. Never raises."""
    if not _enabled():
        return True

    now = time.monotonic()
    with _lock:
        fresh = _state["ok"] is not None and (now - _state["checked_at"]) < CACHE_TTL_SECONDS
        if fresh and not force:
            return bool(_state["ok"])
        if _state["running"]:
            # A probe is already in flight; report the last answer rather than queue another.
            return bool(_state["ok"])
        _state["running"] = True

    ok, detail = False, "probe did not run"
    try:
        ok, detail = _probe_with_timeout()
    except Exception as exc:  # noqa: BLE001 - a check must never take the caller down
        ok, detail = False, f"{type(exc).__name__}: {exc}"
    finally:
        with _lock:
            _state.update(ok=ok, detail=detail, checked_at=time.monotonic(), running=False)

    if ok:
        log.info("SUPABASE_SELFCHECK ok: %s", detail)
    else:
        log.error(
            "SUPABASE_SELFCHECK FAILED: %s. The Supabase service key was not accepted, so every "
            "database call will fail until this is fixed. Likely cause: SUPABASE_SERVICE_ROLE_KEY "
            "is wrong for this project or was rotated, or the installed supabase-py cannot read "
            "its format.",
            detail,
        )
    return ok


def status() -> str:
    """Return "ok" or "error" for /health. Never raises, never blocks longer than one probe."""
    if not _enabled():
        return "disabled"
    try:
        return "ok" if check() else "error"
    except Exception:  # noqa: BLE001 - /health must answer whatever happens here
        log.exception("SUPABASE_SELFCHECK: status raised; reporting error")
        return "error"


def startup_check() -> None:
    """Run once at boot. Reports, never raises: the app must come up either way."""
    if not _enabled():
        log.info("SUPABASE_SELFCHECK disabled by SUPABASE_SELF_CHECK=false")
        return
    try:
        check(force=True)
    except Exception:  # noqa: BLE001 - startup must survive a broken check
        log.exception("SUPABASE_SELFCHECK: startup check raised; continuing startup")
