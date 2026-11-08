"""app/models/waypoint.py - schemas for profile, places, event locations and dispatch."""

from datetime import datetime
from uuid import UUID
from pydantic import BaseModel, Field
from typing import Literal

TravelMode = Literal["car", "bicycle", "pedestrian", "metro"]

class TravelModeIn(BaseModel):
    default_travel_mode: TravelMode = "car"

class EventTravelModeIn(BaseModel):
    travel_mode: TravelMode | None = None

class TripStartIn(BaseModel):
    event_id: UUID
    departed_at: datetime
    observation_id: UUID | None = None

class TripOutcomeIn(BaseModel):
    event_id: UUID
    outcome: Literal["on_time", "late_5_10", "late_15_plus"]


class HomeIn(BaseModel):
    name: str = "Home"
    address: str | None = None
    lat: float = Field(ge=-90, le=90)
    lng: float = Field(ge=-180, le=180)


class ProfileOut(BaseModel):
    home_name: str | None = None
    home_address: str | None = None
    home_lat: float | None = None
    home_lng: float | None = None
    default_buffer_minutes: int = 10
    default_travel_mode: TravelMode = "car"


class BufferIn(BaseModel):
    default_buffer_minutes: int = Field(ge=0, le=240)


class PlaceIn(BaseModel):
    name: str
    address: str | None = None
    lat: float = Field(ge=-90, le=90)
    lng: float = Field(ge=-180, le=180)


class PlaceOut(PlaceIn):
    id: UUID


class GeocodeResult(BaseModel):
    display_name: str
    lat: float
    lng: float


class EventLocationIn(BaseModel):
    place_id: UUID | None = None
    # alternatively a one-off location
    name: str | None = None
    lat: float | None = Field(default=None, ge=-90, le=90)
    lng: float | None = Field(default=None, ge=-180, le=180)


class BulkAssignIn(BaseModel):
    place_id: UUID
    event_ids: list[UUID] | None = None
    # or: every event whose title matches (case-insensitive substring) in a date range
    title_contains: str | None = None
    only_missing_location: bool = True
    from_date: datetime | None = None
    to_date: datetime | None = None


class BufferOverrideIn(BaseModel):
    buffer_override_minutes: int | None = Field(default=None, ge=0, le=240)


class AssignResult(BaseModel):
    updated: int


class RouteSummary(BaseModel):
    label: str
    distance_m: int
    travel_minutes: int
    free_flow_minutes: int
    traffic_delay_minutes: int
    congested: bool
    polyline: list[tuple[float, float]] = []
    maps_url: str | None = None


class DispatchPlan(BaseModel):
    event_id: UUID
    title: str | None = None
    event_start: datetime
    origin: str                     # 'home' or 'last_location'
    buffer_minutes: int
    buffer_source: str = "general"   # event | category | general
    leave_at: datetime
    state: str                      # upcoming | now | late
    usual: RouteSummary
    alternative: RouteSummary | None = None
    message: str
    computed_at: datetime
    travel_mode: TravelMode = "car"
    travel_low_minutes: int = 0
    travel_high_minutes: int = 0
    allowance_minutes: int = 0
    estimate_note: str = ""
    requested_depart_at: datetime | None = None
    observation_id: UUID | None = None
    get_ready_at: datetime | None = None

