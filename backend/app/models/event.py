"""
app/models/event.py — Pydantic schemas for calendar event endpoints.
"""

from datetime import datetime
from uuid import UUID
from pydantic import BaseModel


class CalendarEventOut(BaseModel):
    """Schema for a single calendar event returned by the API."""
    id: UUID
    title: str | None = None
    start_time: datetime
    end_time: datetime
    location_name: str | None = None
    lat: float | None = None
    lng: float | None = None
    place_id: UUID | None = None
    location_source: str | None = None
    buffer_override_minutes: int | None = None
    travel_mode: str | None = None
    category_id: int | None = None
    category_name: str | None = None
    buffer_minutes: int | None = None
    block_id: UUID | None = None
    notif_scheduled: bool = False
    notif_sent: bool = False


class EventCreateIn(BaseModel):
    """A manual event created in the app (long-press add). It has no Google id, so
    sync never deletes it and never overwrites it."""
    title: str
    start_time: datetime
    end_time: datetime
    place_id: UUID | None = None
    location_name: str | None = None
    travel_mode: str | None = None
    category_id: int | None = None


class CategoryAssignIn(BaseModel):
    """Assign a category to an event; null clears it so the buffer falls back to
    the general default."""
    travel_mode: str | None = None
    category_id: int | None = None


class SyncResponse(BaseModel):
    """Response from POST /calendar/sync."""
    message: str
    events_synced: int
