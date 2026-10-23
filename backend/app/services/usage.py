"""Monthly TomTom call counter, so we stop before the free quota is spent (never overspend)."""
from datetime import datetime, timezone

import logging

log = logging.getLogger("waypoint.usage")


def month_key(now: datetime | None = None) -> str:
    return (now or datetime.now(timezone.utc)).strftime("%Y-%m")


def reserve_call(db, limit: int, now: datetime | None = None) -> bool:
    """Count one TomTom call. False means the monthly budget is used up.
    If the counter table is unavailable we allow the call and log it; TomTom's own 429
    still protects the quota, and the caller reports traffic as unavailable."""
    key = month_key(now)
    try:
        row = db.table("api_usage").select("tomtom_calls").eq("month", key).execute().data
        used = row[0]["tomtom_calls"] if row else 0
        if used >= limit:
            return False
        db.table("api_usage").upsert({"month": key, "tomtom_calls": used + 1}).execute()
    except Exception as exc:  # noqa: BLE001
        log.warning("usage counter unavailable: %s", exc)
    return True
