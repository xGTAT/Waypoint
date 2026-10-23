"""
app/services/dispatch.py - pure leave-time maths. No I/O, easy to test.

leave_at = event_start - travel_time - buffer

The buffer is the user's own preference, resolved in this order:
  per-event override  >  event category buffer  >  user's general default.
"""

from dataclasses import dataclass
from datetime import datetime, timedelta

DEFAULT_BUFFER_MINUTES = 10
# An alternative is only worth suggesting if it saves at least this much.
MIN_SAVING_SECONDS = 180
# A route counts as congested when live traffic adds at least this share of free-flow time.
CONGESTION_DELAY_RATIO = 0.25
CONGESTION_MIN_DELAY_SECONDS = 180


@dataclass
class RouteOption:
    index: int
    label: str
    distance_m: int
    travel_s: int            # with live traffic
    free_flow_s: int         # no traffic
    delay_s: int             # traffic delay
    points: list[tuple[float, float]]


def resolve_buffer(override: int | None, category: int | None, default: int | None) -> int:
    for v in (override, category, default):
        if v is not None:
            return int(v)
    return DEFAULT_BUFFER_MINUTES


def buffer_source(override: int | None, category: int | None) -> str:
    """Which setting decided the buffer: event, category or general."""
    if override is not None:
        return "event"
    return "category" if category is not None else "general"


def leave_at(event_start: datetime, travel_s: int, buffer_min: int) -> datetime:
    return event_start - timedelta(seconds=travel_s) - timedelta(minutes=buffer_min)


def is_congested(route: RouteOption) -> bool:
    if route.free_flow_s <= 0:
        return False
    return (
        route.delay_s >= CONGESTION_MIN_DELAY_SECONDS
        and route.delay_s / route.free_flow_s >= CONGESTION_DELAY_RATIO
    )


def pick_alternative(routes: list[RouteOption]) -> RouteOption | None:
    """routes[0] is the usual/fastest-reported route. Suggest an alternative only when
    the usual one is congested and another saves meaningful time."""
    if len(routes) < 2:
        return None
    usual = routes[0]
    if not is_congested(usual):
        return None
    best = min(routes[1:], key=lambda r: r.travel_s)
    if usual.travel_s - best.travel_s >= MIN_SAVING_SECONDS:
        return best
    return None


def alert_state(now: datetime, leave: datetime) -> str:
    """'late' (already past leave time), 'now' (within 5 min), or 'upcoming'."""
    if now >= leave:
        return "late"
    if leave - now <= timedelta(minutes=5):
        return "now"
    return "upcoming"
