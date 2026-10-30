"""
app/api/dispatch.py - leave-time plan for an event: live traffic + user buffer + alternative route.
"""

import re
from datetime import datetime, timedelta, timezone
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


def _sample(points: list) -> list:
    """Every 5th point, plus the final point so the line always ends at the destination."""
    out = list(points[::5])
    if points and (len(points) - 1) % 5:
        out.append(points[-1])
    return out


def _summary(r: d.RouteOption, congested: bool, with_polyline: bool, url: str | None = None) -> RouteSummary:
    return RouteSummary(
        maps_url=url,
        label=r.label, distance_m=r.distance_m,
        travel_minutes=round(r.travel_s / 60), free_flow_minutes=round(r.free_flow_s / 60),
        traffic_delay_minutes=round(r.delay_s / 60), congested=congested,
        polyline=_sample(r.points) if with_polyline else [],
    )


def _parse_dt(v: str) -> datetime:
    """Parse Postgres timestamptz text; pads fractions to 6 digits (py<3.11 needs 3 or 6)."""
    v = v.replace("Z", "+00:00")
    m = re.match(r"^(.*?T[\d:]+)(?:\.(\d+))?(.*)$", v)
    if m:
        v = f"{m.group(1)}.{(m.group(2) or '').ljust(6, '0')[:6]}{m.group(3)}"
    return datetime.fromisoformat(v)


def _log_plan_observation(db, user_id, ev, origin, origin_kind, start, minutes_to_start, arrive_by, usual, now):
    """One row per real TomTom plan call: the raw material for judging a learned-traffic
    model on real routes later (migration 005). Coordinates are rounded to about 100 m.
    Best-effort: logging must never break a plan, and the table may not exist yet."""
    try:
        olat, olng = round(float(origin[0]), 3), round(float(origin[1]), 3)
        dlat, dlng = round(float(ev["lat"]), 3), round(float(ev["lng"]), 3)
        db.table("plan_observations").insert({
            "user_id": user_id,
            "event_id": ev["id"],
            "origin_kind": origin_kind,
            "origin_lat": olat,
            "origin_lng": olng,
            "dest_lat": dlat,
            "dest_lng": dlng,
            "provider": "tomtom",
            "route_key": f"{olat},{olng}>{dlat},{dlng}",
            "observed_dow": now.isoweekday(),
            "observed_hour": now.hour,
            "event_start": start.isoformat(),
            "minutes_to_start": int(minutes_to_start),
            "arrive_by": arrive_by,
            "travel_s": int(usual.travel_s),
            "free_flow_s": int(usual.free_flow_s),
            "delay_s": int(usual.delay_s),
            "observed_at": now.isoformat(),
        }).execute()
    except Exception:
        pass


async def _build_plan(
    user_id: str, event_id: str, settings: Settings,
    *, now: datetime | None = None, fetch=fetch_routes, polyline: bool = False, origin_mode: str = "auto",
    prefetched: tuple | None = None,
) -> DispatchPlan:
    db = get_service_client()
    now = now or datetime.now(timezone.utc)

    if prefetched is not None:
        # build_plan already read these rows for the cache key; reuse them instead
        # of three identical queries.
        ev, prof, cat_buffer = prefetched
        if ev is None:
            raise HTTPException(404, "Event not found.")
        if ev.get("is_all_day"):
            raise HTTPException(422, "All-day events have no leave time.")
        if ev.get("lat") is None or ev.get("lng") is None:
            raise HTTPException(422, "This event has no location yet. Set one first.")
    else:
        ev = (
            db.table("calendar_events")
            .select("id, title, start_time, lat, lng, category_id, buffer_override_minutes, is_all_day")
            .eq("id", event_id).eq("user_id", user_id).execute()
        )
        if not ev.data:
            raise HTTPException(404, "Event not found.")
        ev = ev.data[0]
        if ev.get("is_all_day"):
            raise HTTPException(422, "All-day events have no leave time.")
        if ev.get("lat") is None or ev.get("lng") is None:
            raise HTTPException(422, "This event has no location yet. Set one first.")

        prof = (
            db.table("users")
            .select("home_lat, home_lng, default_buffer_minutes, last_lat, last_lng, last_location_at")
            .eq("id", user_id).execute()
        )
        prof = prof.data[0] if prof.data else {}

    # origin: in "auto" mode a fresh phone location (< 15 min) if we have one, otherwise home.
    # In "home" mode always the saved home, even when the phone location is fresh.
    origin, origin_kind = None, "home"
    if origin_mode != "home" and prof.get("last_lat") is not None and prof.get("last_location_at"):
        age = (now - _parse_dt(prof["last_location_at"])).total_seconds()
        if age < 15 * 60:
            origin, origin_kind = (prof["last_lat"], prof["last_lng"]), "last_location"
    if origin is None:
        if prof.get("home_lat") is None:
            raise HTTPException(422, "Set your home location first.")
        origin = (prof["home_lat"], prof["home_lng"])

    if prefetched is None:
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
    _log_plan_observation(
        db, user_id, ev, origin, origin_kind, start, minutes_to_start,
        arrive_at is not None, usual, now,
    )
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
_PLAN_LOCKS: dict = {}
# The reuse window is tiered by how far the event is: far events get arrive-by
# (historical-traffic) estimates that barely move, so they can be reused longer;
# inside the live window traffic moves minute to minute. Matches the app's tiered
# refresh cadence (>3 h hourly, 1-3 h 30 min, <1 h 15 min).
_PLAN_TTL_LIVE_S = 600
_PLAN_TTL_MID_S = 1800
_PLAN_TTL_FAR_S = 3600


def _plan_ttl_s(minutes_to_start: float) -> int:
    """Cache reuse window for an event this many minutes from starting (tiered schedule)."""
    if minutes_to_start > 180:
        return _PLAN_TTL_FAR_S
    if minutes_to_start > 60:
        return _PLAN_TTL_MID_S
    return _PLAN_TTL_LIVE_S


def _with_polyline(plan, want: bool):
    """The stored plan carries geometry; callers that did not ask for it get empty lines."""
    if want:
        return plan
    cp = (lambda m, **u: m.model_copy(update=u)) if hasattr(plan, "model_copy") else (lambda m, **u: m.copy(update=u))
    return cp(plan, usual=cp(plan.usual, polyline=[]),
              alternative=cp(plan.alternative, polyline=[]) if plan.alternative else None)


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
    want_polyline = bool(a.get("polyline"))
    home_only = a.get("origin_mode") == "home" or not fresh
    if home_only:
        # The phone position cannot change this plan, so it must not change the cache key either.
        prof0.pop("last_lat", None); prof0.pop("last_lng", None)
    # The key does not include the geometry flag: one stored plan (with geometry) serves both the
    # map and the alert refresh, so asking for the map line never costs a second TomTom call.
    blob = json.dumps([ev, cat, prof0, "home" if home_only else "phone"], sort_keys=True, default=str)
    key = (str(user_id), str(event_id), hashlib.sha256(blob.encode()).hexdigest())
    lock = _PLAN_LOCKS.setdefault(key, asyncio.Lock())
    async with lock:
        mts = 0.0
        if ev and ev[0].get("start_time"):
            mts = (_parse_dt(ev[0]["start_time"]) - datetime.now(timezone.utc)).total_seconds() / 60
        ttl = _plan_ttl_s(mts)
        hit = _PLAN_CACHE.get(key)
        if hit and time.monotonic() - hit[0] < hit[1]:
            return _with_polyline(hit[2], want_polyline)
        full = dict(a)
        full["polyline"] = True
        if "prefetched" in inspect.signature(_build_plan).parameters:
            cat_buf = cat[0].get("buffer_minutes") if cat else None
            full["prefetched"] = (ev[0] if ev else None, (prof[0] if prof else {}), cat_buf)
        plan = await _build_plan(**full)
        _PLAN_CACHE[key] = (time.monotonic(), ttl, plan)
        return _with_polyline(plan, want_polyline)

@router.get("/plan/{event_id}", response_model=DispatchPlan)
async def plan_for_event(
    event_id: UUID, user: CurrentUser,
    polyline: bool = Query(False, description="Include route geometry for map display"),
    origin: str = Query("auto", pattern="^(auto|home)$", description="auto: fresh phone location, else home. home: always the saved home."),
    settings: Settings = Depends(get_settings),
):
    return await build_plan(user["sub"], str(event_id), settings, polyline=polyline, origin_mode=origin)


MAX_FIX_AGE_S = 900   # the same 15-minute freshness the origin rule uses


@router.post("/location", status_code=204)
async def update_location(
    user: CurrentUser,
    lat: float = Query(ge=-90, le=90),
    lng: float = Query(ge=-180, le=180),
    age_s: int = Query(0, ge=0, le=86400, description="How old the phone's fix was when it was sent. Omitted means just now."),
):
    """Phone reports its last known position; used as route origin when fresh.

    The fix time is the arrival time minus age_s, so a fix that waited on the phone (or was sent late) is not made to look
    newer than it is. A fix already past the freshness window is ignored, and a fix not newer than the stored one changes nothing.
    """
    if age_s >= MAX_FIX_AGE_S:
        return
    fixed_at = (datetime.now(timezone.utc) - timedelta(seconds=age_s)).replace(microsecond=0)
    stamp = fixed_at.strftime("%Y-%m-%dT%H:%M:%SZ")
    # One UPDATE with the condition in its WHERE: Postgres takes the row lock and re-checks the condition, so two concurrent
    # reports cannot leave the older fix as the stored one. A fix not newer than the stored one changes no row.
    get_service_client().table("users").update({
        "last_lat": lat, "last_lng": lng, "last_location_at": stamp,
    }).eq("id", user["sub"]).or_(f"last_location_at.is.null,last_location_at.lt.{stamp}").execute()

