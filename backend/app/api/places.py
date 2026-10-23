"""
app/api/places.py - profile (home + general buffer), saved places, geocode search.
"""

import asyncio
from uuid import UUID

import httpx
from fastapi import APIRouter, HTTPException, Query

from app.core.database import get_service_client
from app.core.security import CurrentUser
from app.models.waypoint import (
    BufferIn, GeocodeResult, HomeIn, PlaceIn, PlaceOut, ProfileOut,
)

router = APIRouter(tags=["Places"])

_geocode_lock = asyncio.Lock()


@router.get("/profile", response_model=ProfileOut)
async def get_profile(user: CurrentUser):
    res = (
        get_service_client().table("users")
        .select("home_name, home_address, home_lat, home_lng, default_buffer_minutes")
        .eq("id", user["sub"]).execute()
    )
    return res.data[0] if res.data else ProfileOut()


@router.put("/profile/home", response_model=ProfileOut)
async def set_home(body: HomeIn, user: CurrentUser):
    client = get_service_client()
    client.table("users").update({
        "home_name": body.name, "home_address": body.address,
        "home_lat": body.lat, "home_lng": body.lng,
    }).eq("id", user["sub"]).execute()
    return await get_profile(user)


@router.put("/profile/buffer", response_model=ProfileOut)
async def set_default_buffer(body: BufferIn, user: CurrentUser):
    get_service_client().table("users").update(
        {"default_buffer_minutes": body.default_buffer_minutes}
    ).eq("id", user["sub"]).execute()
    return await get_profile(user)


@router.get("/places", response_model=list[PlaceOut])
async def list_places(user: CurrentUser):
    res = (
        get_service_client().table("places")
        .select("id, name, address, lat, lng")
        .eq("user_id", user["sub"]).order("name").execute()
    )
    return res.data


@router.post("/places", response_model=PlaceOut, status_code=201)
async def create_place(body: PlaceIn, user: CurrentUser):
    res = get_service_client().table("places").insert(
        {"user_id": user["sub"], **body.model_dump()}
    ).execute()
    return res.data[0]


@router.delete("/places/{place_id}", status_code=204)
async def delete_place(place_id: UUID, user: CurrentUser):
    get_service_client().table("places").delete() \
        .eq("id", str(place_id)).eq("user_id", user["sub"]).execute()


@router.get("/places/search", response_model=list[GeocodeResult])
async def search_address(user: CurrentUser, q: str = Query(min_length=3, max_length=200)):
    """Address search for the 'add place' / 'set home' screens (OpenStreetMap Nominatim)."""
    async with _geocode_lock:  # Nominatim allows 1 request per second
        async with httpx.AsyncClient(timeout=15) as client:
            resp = await client.get(
                "https://nominatim.openstreetmap.org/search",
                params={"q": q, "format": "json", "limit": 5},
                headers={"User-Agent": "Waypoint-Smart-Dispatcher/1.0"},
            )
        await asyncio.sleep(1.1)
    if resp.status_code != 200:
        raise HTTPException(502, "Address search is unavailable right now.")
    return [
        GeocodeResult(display_name=r["display_name"], lat=float(r["lat"]), lng=float(r["lon"]))
        for r in resp.json()
    ]
