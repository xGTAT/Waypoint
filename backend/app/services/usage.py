"""TomTom call budget, enforced in the database so it is atomic and survives restarts.

Two counters:
- the global monthly budget (api_usage, migration 002), the backstop for the whole service;
- a per-user daily allowance (api_usage_user_day, migration 011), so one account cannot
  spend the shared monthly allowance on its own.
"""
from datetime import datetime, timezone

import logging

log = logging.getLogger("waypoint.usage")

# reserve_user_call outcomes
OK = "ok"
USER_LIMIT = "user_limit"
GLOBAL_LIMIT = "global_limit"


class BudgetUnavailable(Exception):
    """The counter could not be read or written. We fail closed: no counter, no TomTom call."""


def month_key(now: datetime | None = None) -> str:
    return (now or datetime.now(timezone.utc)).strftime("%Y-%m")


def day_key(now: datetime | None = None) -> str:
    return (now or datetime.now(timezone.utc)).strftime("%Y-%m-%d")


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


def reserve_user_call(
    db, user_id: str, user_limit: int, global_limit: int, now: datetime | None = None,
) -> str:
    """Count one TomTom call for this user today and for the service this month.

    Returns OK, USER_LIMIT (this account is done for the day) or GLOBAL_LIMIT (the service
    budget is used up). Both counters move in one database statement, so concurrent requests
    cannot overshoot, and a refused call is not counted. Raises BudgetUnavailable when the
    counter fails, so a broken counter never lets calls through.
    """
    try:
        res = db.rpc("reserve_tomtom_call_for_user", {
            "p_user": str(user_id),
            "p_day": day_key(now),
            "p_month": month_key(now),
            "p_user_limit": int(user_limit),
            "p_global_limit": int(global_limit),
        }).execute()
    except Exception as exc:  # noqa: BLE001
        log.error("traffic budget counter failed: %s", exc)
        raise BudgetUnavailable(str(exc)) from exc
    if res.data in (OK, USER_LIMIT, GLOBAL_LIMIT):
        return res.data
    raise BudgetUnavailable(f"unexpected counter reply: {res.data!r}")
