"""
app/api/calendar.py — Calendar sync and event listing endpoints.
"""

import logging
from datetime import datetime, timedelta, timezone
from uuid import UUID

from fastapi import APIRouter, Depends, HTTPException, Query

from app.core.config import Settings, get_settings
from app.core.database import get_service_client
from app.core.security import CurrentUser
from app.models.event import CalendarEventOut, CategoryAssignIn, EventCreateIn, SyncResponse
from app.models.waypoint import AssignResult, BufferOverrideIn, BulkAssignIn, EventLocationIn
from app.services.calendar_sync import CalendarAccessError, CalendarSyncService

router = APIRouter(prefix="/calendar", tags=["Calendar"])

log = logging.getLogger("waypoint.calendar")


def local_midnight_utc(tz_offset_min: int | None) -> datetime:
    """Start of the user's current day as a UTC instant. `tz_offset_min` is the phone's
    UTC offset in minutes east of UTC (IST = 330). Without it, the UTC day is used."""
    now = datetime.now(timezone.utc)
    if tz_offset_min is None:
        return now.replace(hour=0, minute=0, second=0, microsecond=0)
    if not -14 * 60 <= tz_offset_min <= 14 * 60:
        raise HTTPException(422, "Invalid time zone offset.")
    zone = timezone(timedelta(minutes=tz_offset_min))
    local = now.astimezone(zone).replace(hour=0, minute=0, second=0, microsecond=0)
    return local.astimezone(timezone.utc)


@router.post("/sync", response_model=SyncResponse)
async def sync_calendar(
    user: CurrentUser,
    settings: Settings = Depends(get_settings),
):
    """
    Trigger a manual Google Calendar sync for the authenticated user.

    Fetches upcoming events from Google Calendar, geocodes their locations,
    and upserts them into the calendar_events table.
    """
    user_id = user["sub"]
    service = CalendarSyncService(settings)
    try:
        count = await service.sync_user_events(user_id)
    except CalendarAccessError as exc:
        # Greppable in Render's logs: `calendar_sync_refused` finds every refused sync, and the
        # code says which of the four causes it was. The API response below is unchanged.
        log.warning(
            "calendar_sync_refused code=%s user_id=%s detail=%s",
            exc.code, user_id, exc.detail or "none",
        )
        message = (
            "The saved Google connection can't be read by this server (its encryption key changed). Sign out and sign in with Google again."
            if exc.code == "token_unreadable"
            else "Google Calendar access is not available. Reconnect Google and tick the Calendar permission."
        )
        raise HTTPException(409, {"code": exc.code, "message": message})
    return SyncResponse(message="Calendar sync complete.", events_synced=count)


@router.post("/events", response_model=CalendarEventOut, status_code=201)
async def create_event(body: EventCreateIn, user: CurrentUser):
    """Create a manual event. With a saved place it copies that pin; sync ignores
    manual events (no gcal id), so they are never re-geocoded or stale-deleted."""
    if body.end_time <= body.start_time:
        raise HTTPException(422, "End time must be after the start time.")
    db = get_service_client()
    row = {
        "user_id": user["sub"],
        "title": body.title.strip() or "(No title)",
        "start_time": body.start_time.isoformat(),
        "end_time": body.end_time.isoformat(),
    }
    if body.category_id is not None:
        cat = (
            db.table("event_categories").select("id")
            .eq("id", body.category_id).eq("user_id", user["sub"]).execute().data
        )
        if not cat:
            raise HTTPException(404, "That category does not exist.")
        row["category_id"] = body.category_id
    if body.place_id:
        place = (
            db.table("places").select("id, name, lat, lng")
            .eq("id", str(body.place_id)).eq("user_id", user["sub"]).execute().data
        )
        if not place:
            raise HTTPException(404, "That place does not exist.")
        p = place[0]
        row.update({
            "place_id": str(p["id"]), "location_name": p["name"],
            "lat": p["lat"], "lng": p["lng"],
            "location": f"POINT({p['lng']} {p['lat']})",
            "location_source": "user",
        })
    elif body.location_name and body.location_name.strip():
        row["location_name"] = body.location_name.strip()
    res = db.table("calendar_events").insert(row).execute()
    return res.data[0]


@router.delete("/events/{event_id}", status_code=204)
async def delete_event(event_id: UUID, user: CurrentUser):
    """Delete an event in the app. A Google event also leaves a tombstone
    (calendar_deletions, migration 006) so the next sync does not re-add it;
    the event in Google Calendar itself is never touched."""
    db = get_service_client()
    rows = (
        db.table("calendar_events").select("id, gcal_event_id")
        .eq("id", str(event_id)).eq("user_id", user["sub"]).execute().data
    )
    if not rows:
        raise HTTPException(404, "That event does not exist.")
    gcal_id = rows[0].get("gcal_event_id")
    if gcal_id:
        try:
            db.table("calendar_deletions").upsert(
                {"user_id": user["sub"], "gcal_event_id": gcal_id}
            ).execute()
        except Exception:
            pass  # pre-migration database: the row delete below still applies
    db.table("calendar_events").delete().eq("id", str(event_id)).eq("user_id", user["sub"]).execute()


@router.get("/events", response_model=list[CalendarEventOut])
async def get_todays_events(
    user: CurrentUser,
    tz_offset_min: int | None = Query(None, description="Phone UTC offset in minutes, e.g. 330"),
    settings: Settings = Depends(get_settings),
):
    """
    Return today's calendar events for the authenticated user.

    Events are returned in chronological order and include category
    and block information if available.
    """
    user_id = user["sub"]
    service = CalendarSyncService(settings)
    events = await service.get_events_today(user_id, local_midnight_utc(tz_offset_min))
    return events


EVENT_COLS = (
    "id, title, start_time, end_time, location_name, lat, lng, category_id, "
    "block_id, place_id, location_source, buffer_override_minutes, travel_mode, notif_scheduled, notif_sent, "
    "is_all_day"
)


@router.get("/range")
async def events_in_range(
    user: CurrentUser,
    days: int = Query(14, ge=1, le=60),
    start: datetime | None = None,
    needs_location: bool = False,
    tz_offset_min: int | None = Query(None, description="Phone UTC offset in minutes, e.g. 330"),
):
    """Events from `start` (default: start of today UTC) for `days` days. Use
    needs_location=true to list the events that still need a place assigned."""
    start = start or local_midnight_utc(tz_offset_min)
    q = (
        get_service_client().table("calendar_events").select(EVENT_COLS)
        .eq("user_id", user["sub"])
        .gte("start_time", start.isoformat())
        .lt("start_time", (start + timedelta(days=days)).isoformat())
        .order("start_time")
    )
    if needs_location:
        q = q.is_("lat", "null")
    return q.execute().data


async def _place(db, user_id: str, place_id) -> dict:
    p = db.table("places").select("id, name, lat, lng").eq("id", str(place_id)) \
        .eq("user_id", user_id).execute()
    if not p.data:
        raise HTTPException(404, "Place not found.")
    return p.data[0]


@router.put("/events/{event_id}/location")
async def set_event_location(event_id: UUID, body: EventLocationIn, user: CurrentUser):
    """Assign a saved place (or a one-off lat/lng) to a single event."""
    db = get_service_client()
    if body.place_id:
        p = await _place(db, user["sub"], body.place_id)
        patch = {"place_id": p["id"], "location_name": p["name"], "lat": p["lat"],
                 "lng": p["lng"], "location_source": "user"}
    elif body.lat is not None and body.lng is not None:
        patch = {"place_id": None, "location_name": body.name, "lat": body.lat,
                 "lng": body.lng, "location_source": "user"}
    else:
        raise HTTPException(422, "Provide place_id or lat and lng.")
    res = db.table("calendar_events").update(patch) \
        .eq("id", str(event_id)).eq("user_id", user["sub"]).execute()
    if not res.data:
        raise HTTPException(404, "Event not found.")
    return res.data[0]


@router.post("/events/assign-place", response_model=AssignResult)
async def bulk_assign_place(body: BulkAssignIn, user: CurrentUser):
    """Assign one saved place to many events (e.g. all of a day's classes), by explicit
    ids and/or by title match over a date range."""
    if not body.event_ids and not body.title_contains and not (body.from_date and body.to_date):
        raise HTTPException(422, "Give event_ids, title_contains, or a from_date/to_date range.")
    db = get_service_client()
    p = await _place(db, user["sub"], body.place_id)
    q = db.table("calendar_events").select("id, title, lat").eq("user_id", user["sub"])
    if body.event_ids:
        q = q.in_("id", [str(i) for i in body.event_ids])
    if body.from_date:
        q = q.gte("start_time", body.from_date.isoformat())
    if body.to_date:
        q = q.lt("start_time", body.to_date.isoformat())
    rows = q.execute().data
    ids = []
    for r in rows:
        if body.title_contains and body.title_contains.lower() not in (r.get("title") or "").lower():
            continue
        if body.only_missing_location and r.get("lat") is not None and not body.event_ids:
            continue
        ids.append(r["id"])
    if ids:
        db.table("calendar_events").update({
            "place_id": p["id"], "location_name": p["name"], "lat": p["lat"],
            "lng": p["lng"], "location_source": "user",
        }).in_("id", ids).eq("user_id", user["sub"]).execute()
    return AssignResult(updated=len(ids))


@router.delete("/events/{event_id}/location")
async def clear_event_location(event_id: UUID, user: CurrentUser):
    """Remove the place from one event. Saved places and other events are untouched."""
    res = get_service_client().table("calendar_events") \
        .update({"place_id": None, "location_name": None, "lat": None, "lng": None, "location_source": "cleared"}) \
        .eq("id", str(event_id)).eq("user_id", user["sub"]).execute()
    if not res.data:
        raise HTTPException(404, "Event not found.")
    return {"cleared": True}


@router.put("/events/{event_id}/category")
async def set_event_category(event_id: UUID, body: CategoryAssignIn, user: CurrentUser):
    """Per-event category. Send null to clear it; the leave-time buffer then falls
    back to the general default (category beats general when set, a per-event
    buffer override beats both)."""
    db = get_service_client()
    if body.category_id is not None:
        cat = (
            db.table("event_categories").select("id")
            .eq("id", body.category_id).eq("user_id", user["sub"]).execute().data
        )
        if not cat:
            raise HTTPException(404, "That category does not exist.")
    res = (
        db.table("calendar_events")
        .update({"category_id": body.category_id})
        .eq("id", str(event_id)).eq("user_id", user["sub"]).execute()
    )
    if not res.data:
        raise HTTPException(404, "Event not found.")
    return res.data[0]


@router.put("/events/{event_id}/buffer")
async def set_event_buffer(event_id: UUID, body: BufferOverrideIn, user: CurrentUser):
    """Per-event arrival buffer. Send null to fall back to category / general default."""
    res = get_service_client().table("calendar_events") \
        .update({"buffer_override_minutes": body.buffer_override_minutes}) \
        .eq("id", str(event_id)).eq("user_id", user["sub"]).execute()
    if not res.data:
        raise HTTPException(404, "Event not found.")
    return res.data[0]



from app.models.waypoint import EventTravelModeIn

@router.put("/events/{event_id}/travel-mode")
async def set_event_travel_mode(event_id: UUID, body: EventTravelModeIn, user: CurrentUser):
    result = get_service_client().table("calendar_events").update(body.model_dump()).eq("id", str(event_id)).eq("user_id", user["sub"]).execute()
    if not result.data:
        raise HTTPException(404, "Event not found.")
    return {"updated": 1}
