"""Interval-censored feedback, not measured trip durations or a learned numeric shift."""
from datetime import datetime, timedelta
from math import ceil
from statistics import median
from zoneinfo import ZoneInfo

LOCAL_ZONE = ZoneInfo("Asia/Kolkata")
MIN_SAMPLES = 5

def stamp(value):
    return value if isinstance(value, datetime) else datetime.fromisoformat(value.replace("Z", "+00:00"))

def duration_bounds(row):
    """Seconds; None endpoint means unbounded. Late/missing departures are ineligible."""
    if str(row.get("route_key", "")).startswith("test:"):
        return None
    if not row.get("actual_departed_at") or not row.get("outcome"):
        return None
    departed = stamp(row["actual_departed_at"])
    if departed > stamp(row["planned_leave_at"]):
        return None
    start = stamp(row["event_start"])
    if departed >= start:
        return None
    until_start = (start - departed).total_seconds()
    kind = row["outcome"]
    if kind == "on_time":
        return (0, until_start)
    if kind == "late_5_10":
        return (until_start + 300, until_start + 600)
    if kind == "late_15_plus":
        return (until_start + 900, None)
    return None

def allowance(travel_s, rows):
    """Never narrows, never compounds. Feedback only permits capped heuristic widening."""
    eligible = [(r, duration_bounds(r)) for r in rows]
    eligible = [(r,b) for r,b in eligible if b is not None]
    over = sum(b[0] > r["provider_travel_s"] for r,b in eligible)
    often = len(eligible) >= MIN_SAMPLES and over >= 3 and over * 2 >= len(eligible)
    # Retain a cold-start allowance. Evidence can widen it but never silently shrink it.
    ratio = 0.25 if often else 0.15
    extra = min(600, ceil(travel_s * ratio / 60) * 60)
    return extra, len(eligible), ("Trips on this route have often run over." if often else "Includes a planning allowance; not a guaranteed arrival window.")

def bucket(at):
    local = stamp(at).astimezone(LOCAL_ZONE)
    return local.isoweekday(), local.hour

def feedback_rows(db, user_id, route_key, mode, at):
    dow, hour = bucket(at)
    try:
        return db.table("trip_outcomes").select("*").eq("user_id", user_id).eq("route_key", route_key).eq("travel_mode", mode).eq("departure_dow", dow).eq("departure_hour", hour).order("created_at", desc=True).limit(100).execute().data or []
    except Exception:
        return []  # Missing feedback must not stop the provider estimate.
