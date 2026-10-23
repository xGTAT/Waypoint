"""Monthly TomTom call budget, enforced in the database so it is atomic and survives restarts."""
from datetime import datetime, timezone

import logging

log = logging.getLogger("waypoint.usage")


class BudgetUnavailable(Exception):
    """The counter could not be read or written. We fail closed: no counter, no TomTom call."""


def month_key(now: datetime | None = None) -> str:
    return (now or datetime.now(timezone.utc)).strftime("%Y-%m")


def reserve_call(db, limit: int, now: datetime | None = None) -> bool:
    """Count one TomTom call. True: allowed. False: budget used up.
    Raises BudgetUnavailable when the counter fails, so a broken counter never lets calls through."""
    try:
        res = db.rpc("reserve_tomtom_call", {"p_month": month_key(now), "p_limit": limit}).execute()
    except Exception as exc:  # noqa: BLE001
        log.error("traffic budget counter failed: %s", exc)
        raise BudgetUnavailable(str(exc)) from exc
    if res.data is True or res.data is False:
        return res.data
    raise BudgetUnavailable(f"unexpected counter reply: {res.data!r}")
