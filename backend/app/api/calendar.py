"""
app/api/calendar.py — Calendar sync and event listing endpoints.
"""

from fastapi import APIRouter, Depends

from app.core.config import Settings, get_settings
from app.core.security import CurrentUser
from app.models.event import CalendarEventOut, SyncResponse
from app.services.calendar_sync import CalendarSyncService

router = APIRouter(prefix="/calendar", tags=["Calendar"])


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
    count = await service.sync_user_events(user_id)
    return SyncResponse(message="Calendar sync complete.", events_synced=count)


@router.get("/events", response_model=list[CalendarEventOut])
async def get_todays_events(
    user: CurrentUser,
    settings: Settings = Depends(get_settings),
):
    """
    Return today's calendar events for the authenticated user.

    Events are returned in chronological order and include category
    and block information if available.
    """
    user_id = user["sub"]
    service = CalendarSyncService(settings)
    events = await service.get_events_today(user_id)
    return events
