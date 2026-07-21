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
    latitude: float | None = None
    longitude: float | None = None
    category_name: str | None = None
    buffer_minutes: int | None = None
    block_id: UUID | None = None
    notif_scheduled: bool = False
    notif_sent: bool = False


class SyncResponse(BaseModel):
    """Response from POST /calendar/sync."""
    message: str
    events_synced: int
