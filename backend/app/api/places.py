"""
app/api/places.py - profile (home + general buffer), saved places, geocode search.
"""

import asyncio
import urllib.parse
from uuid import UUID

import httpx
from fastapi import APIRouter, Depends, HTTPException, Query

from app.core.config import Settings, get_settings
from app.core.database import get_service_client
from app.core.security import CurrentUser
from app.models.waypoint import (
    BufferIn, GeocodeResult, HomeIn, PlaceIn, PlaceOut, ProfileOut,
)
from app.services import usage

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
async def search_address(
    user: CurrentUser,
    q: str = Query(min_length=3, max_length=200),
    settings: Settings = Depends(get_settings),
):
    """Address search for the 'add place' / 'set home' screens.

    TomTom Search is the primary source (fast, no rate lock). OpenStreetMap
    Nominatim is the fallback when TomTom is not configured, over budget or down.
    """
    results = await _tomtom_search(q, settings)
    if results is not None:
        return results
    return await _nominatim_search(q)


async def _tomtom_search(q: str, settings: Settings) -> list[GeocodeResult] | None:
    """Fuzzy place search via TomTom. None means 'could not serve': caller falls back."""
    if not settings.tomtom_api_key:
        return None
    try:
        if not usage.reserve_call(get_service_client(), settings.tomtom_monthly_limit):
            return None  # monthly budget used up: fall back to the free geocoder
    except usage.BudgetUnavailable:
        return None
    try:
        async with httpx.AsyncClient(timeout=10) as client:
            resp = await client.get(
                "https://api.tomtom.com/search/2/search/" + urllib.parse.quote(q) + ".json",
                params={"key": settings.tomtom_api_key, "limit": 5, "typeahead": "true"},
            )
    except httpx.HTTPError:
        return None
    if resp.status_code != 200:
        return None
    try:
        hits = resp.json().get("results", [])
        return [
            GeocodeResult(
                display_name=h["address"]["freeformAddress"],
                lat=float(h["position"]["lat"]), lng=float(h["position"]["lon"]),
            )
            for h in hits
            if h.get("address", {}).get("freeformAddress") and h.get("position")
        ]
    except (ValueError, KeyError, TypeError):
        return None


async def _nominatim_search(q: str) -> list[GeocodeResult]:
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
    try:
        data = resp.json()
    except ValueError:
        raise HTTPException(502, "Address search is unavailable right now.")
    return [
        GeocodeResult(display_name=r["display_name"], lat=float(r["lat"]), lng=float(r["lon"]))
        for r in data
    ]
