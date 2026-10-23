"""
app/api/dispatch.py - leave-time plan for an event: live traffic + user buffer + alternative route.
"""

import re
from datetime import datetime, timezone
from uuid import UUID

from fastapi import APIRouter, Depends, HTTPException, Query

from app.core.config import Settings, get_settings
from app.core.database import get_service_client
from app.core.security import CurrentUser
from app.models.waypoint import DispatchPlan, RouteSummary
from app.services import dispatch as d
from app.services import usage
from app.services.routing import RoutingError, fetch_routes

router = APIRouter(prefix="/dispatch", tags=["Dispatch"])

# Beyond this many minutes before leave time, live traffic can't describe the trip window,
# so we ask TomTom for an arrive-by estimate (historical + known closures) instead.
LIVE_WINDOW_MINUTES = 60


def _summary(r: d.RouteOption, congested: bool, with_polyline: bool) -> RouteSummary:
    return RouteSummary(
        label=r.label, distance_m=r.distance_m,
        travel_minutes=round(r.travel_s / 60), free_flow_minutes=round(r.free_flow_s / 60),
        traffic_delay_minutes=round(r.delay_s / 60), congested=congested,
        polyline=r.points[::5] if with_polyline else [],
    )


def _parse_dt(v: str) -> datetime:
    """Parse Postgres timestamptz text; pads fractions to 6 digits (py<3.11 needs 3 or 6)."""
    v = v.replace("Z", "+00:00")
    m = re.match(r"^(.*?T[\d:]+)(?:\.(\d+))?(.*)$", v)
    if m:
        v = f"{m.group(1)}.{(m.group(2) or '').ljust(6, '0')[:6]}{m.group(3)}"
    return datetime.fromisoformat(v)


async def build_plan(
    user_id: str, event_id: str, settings: Settings,
    *, now: datetime | None = None, fetch=fetch_routes, polyline: bool = False,
) -> DispatchPlan:
    db = get_service_client()
    now = now or datetime.now(timezone.utc)

    ev = (
        db.table("calendar_events")
        .select("id, title, start_time, lat, lng, category_id, buffer_override_minutes")
        .eq("id", event_id).eq("user_id", user_id).execute()
    )
    if not ev.data:
        raise HTTPException(404, "Event not found.")
    ev = ev.data[0]
    if ev.get("lat") is None or ev.get("lng") is None:
        raise HTTPException(422, "This event has no location yet. Set one first.")

    prof = (
        db.table("users")
        .select("home_lat, home_lng, default_buffer_minutes, last_lat, last_lng, last_location_at")
        .eq("id", user_id).execute()
    )
    prof = prof.data[0] if prof.data else {}

    # origin: fresh phone location (< 15 min) if we have one, otherwise home
    origin, origin_kind = None, "home"
    if prof.get("last_lat") is not None and prof.get("last_location_at"):
        age = (now - _parse_dt(prof["last_location_at"])).total_seconds()
        if age < 15 * 60:
            origin, origin_kind = (prof["last_lat"], prof["last_lng"]), "last_location"
    if origin is None:
        if prof.get("home_lat") is None:
            raise HTTPException(422, "Set your home location first.")
        origin = (prof["home_lat"], prof["home_lng"])

    cat_buffer = None
    if ev.get("category_id") is not None:
        c = db.table("event_categories").select("buffer_minutes") \
            .eq("id", ev["category_id"]).eq("user_id", user_id).execute()
        cat_buffer = c.data[0]["buffer_minutes"] if c.data else None
    buffer_min = d.resolve_buffer(
        ev.get("buffer_override_minutes"), cat_buffer, prof.get("default_buffer_minutes")
    )

    start = _parse_dt(ev["start_time"])
    minutes_to_start = (start - now).total_seconds() / 60
    arrive_at = start if minutes_to_start > LIVE_WINDOW_MINUTES + buffer_min else None
    try:
        allowed = usage.reserve_call(db, settings.tomtom_monthly_limit)
    except usage.BudgetUnavailable:
        raise HTTPException(503, {"code": "traffic_unavailable", "message": "Live traffic is unavailable right now."})
    if not allowed:
        raise HTTPException(503, {"code": "traffic_quota", "message": "Live traffic is paused: the monthly traffic budget is used up."})
    try:
        routes = await fetch(
            settings.tomtom_api_key, origin, (ev["lat"], ev["lng"]), arrive_at=arrive_at
        )
    except RoutingError as exc:
        raise HTTPException(503, {"code": "traffic_unavailable", "message": "Live traffic is unavailable right now."})
    if not routes:
        raise HTTPException(502, "No route found between these places.")

    usual = routes[0]
    alt = d.pick_alternative(routes)
    leave = d.leave_at(start, usual.travel_s, buffer_min)
    state = d.alert_state(now, leave)

    # No clock time here: the server only knows UTC, the app formats leave_at in the phone's zone.
    msg = f"{ev.get('title') or 'Your event'}: {round(usual.travel_s/60)} min drive + {buffer_min} min early."
    if alt:
        saved = round((usual.travel_s - alt.travel_s) / 60)
        msg += f" Usual route is congested: the alternative saves about {saved} min."

    return DispatchPlan(
        event_id=ev["id"], title=ev.get("title"), event_start=start, origin=origin_kind,
        buffer_minutes=buffer_min, buffer_source=d.buffer_source(ev.get("buffer_override_minutes"), cat_buffer), leave_at=leave, state=state,
        usual=_summary(usual, d.is_congested(usual), polyline),
        alternative=_summary(alt, False, polyline) if alt else None,
        message=msg, computed_at=now,
    )


@router.get("/plan/{event_id}", response_model=DispatchPlan)
async def plan_for_event(
    event_id: UUID, user: CurrentUser,
    polyline: bool = Query(False, description="Include route geometry for map display"),
    settings: Settings = Depends(get_settings),
):
    return await build_plan(user["sub"], str(event_id), settings, polyline=polyline)


@router.post("/location", status_code=204)
async def update_location(lat: float, lng: float, user: CurrentUser):
    """Phone reports its last known position; used as route origin when fresh."""
    get_service_client().table("users").update({
        "last_lat": lat, "last_lng": lng,
        "last_location_at": datetime.now(timezone.utc).isoformat(),
    }).eq("id", user["sub"]).execute()
