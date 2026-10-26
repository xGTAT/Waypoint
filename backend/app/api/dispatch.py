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


def maps_url(origin: tuple[float, float], dest: tuple[float, float], route: d.RouteOption, *, via: bool) -> str:
    """Google Maps directions link. For an alternative route, a few points sampled along it are
    passed as waypoints so Google starts from that path. Google may still adjust the route."""
    url = (
        "https://www.google.com/maps/dir/?api=1&travelmode=driving"
        f"&origin={origin[0]:.6f},{origin[1]:.6f}&destination={dest[0]:.6f},{dest[1]:.6f}"
    )
    pts = route.points
    if via and len(pts) >= 8:
        picks = [pts[len(pts) * k // 4] for k in (1, 2, 3)]
        url += "&waypoints=" + "%7C".join(f"{la:.6f},{lo:.6f}" for la, lo in picks)
    return url


def _summary(r: d.RouteOption, congested: bool, with_polyline: bool, url: str | None = None) -> RouteSummary:
    return RouteSummary(
        maps_url=url,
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


async def _build_plan(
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
    if not settings.traffic_enabled:
        raise HTTPException(503, {"code": "traffic_paused", "message": "Live traffic is switched off for now."})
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
        usual=_summary(usual, d.is_congested(usual), polyline, maps_url(origin, (ev["lat"], ev["lng"]), usual, via=False)),
        alternative=_summary(alt, False, polyline, maps_url(origin, (ev["lat"], ev["lng"]), alt, via=True)) if alt else None,
        message=msg, computed_at=now,
    )



# Short-lived plan cache: one TomTom request per event per window, so UI refreshes,
# retries and tests do not multiply paid calls. Plans carry their own check time.
_PLAN_CACHE: dict = {}
_PLAN_TTL_S = 600
_PLAN_LOCKS: dict = {}
_PLAN_LOCKS: dict = {}


async def build_plan(*args, **kwargs):
    import asyncio
    import hashlib
    import inspect
    import json
    import time

    bound = inspect.signature(_build_plan).bind(*args, **kwargs)
    bound.apply_defaults()
    a = bound.arguments
    custom = a.get("fetch") is not fetch_routes or a.get("now") is not None
    if custom:
        return await _build_plan(*args, **kwargs)
    # Key covers everything the result depends on: the event row (place, time,
    # buffer override), its category buffer, and the profile (home, fresh phone
    # location, preferences). Any edit changes the key, so a stale plan is never reused.
    db, user_id, event_id = (a.get("db") or get_service_client()), a["user_id"], a["event_id"]
    ev = db.table("calendar_events").select("*").eq("id", event_id).eq("user_id", user_id).execute().data
    prof = db.table("users").select("*").eq("id", user_id).execute().data
    cat = []
    if ev and ev[0].get("category_id") is not None:
        cat = db.table("event_categories").select("*").eq("id", ev[0]["category_id"]).eq("user_id", user_id).execute().data
    prof0 = dict(prof[0]) if prof else {}
    fresh = False
    if prof0.get("last_lat") is not None and prof0.get("last_location_at"):
        fresh = (datetime.now(timezone.utc) - _parse_dt(prof0["last_location_at"])).total_seconds() < 900
    for k in ("last_location_at", "updated_at"):
        prof0.pop(k, None)
    if prof0.get("last_lat") is not None:
        prof0["last_lat"] = round(float(prof0["last_lat"]), 3)
        prof0["last_lng"] = round(float(prof0["last_lng"]), 3)
    blob = json.dumps([ev, cat, prof0, fresh, bool(a.get("polyline"))], sort_keys=True, default=str)
    key = (str(user_id), str(event_id), hashlib.sha256(blob.encode()).hexdigest())
    lock = _PLAN_LOCKS.setdefault(key, asyncio.Lock())
    async with lock:
        hit = _PLAN_CACHE.get(key)
        if hit and time.monotonic() - hit[0] < _PLAN_TTL_S:
            return hit[1]
        plan = await _build_plan(*args, **kwargs)
        _PLAN_CACHE[key] = (time.monotonic(), plan)
        return plan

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

