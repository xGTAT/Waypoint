import logging
"""
app/api/places.py - profile (home + general buffer), saved places, geocode search.
"""

import asyncio
import urllib.parse
from uuid import UUID

import httpx
from fastapi import APIRouter, Depends, Header, HTTPException, Query

from app.core.config import Settings, get_settings
from app.core.database import get_service_client
from app.core.idempotency import run_once
from app.core.security import CurrentUser
from app.models.waypoint import (
    TravelModeIn, BufferIn, GeocodeResult, HomeIn, PlaceIn, PlaceOut, ProfileOut,
)
from app.services import usage
from app.services.saved_data import CapabilityOff, delete_saved_data_atomic

router = APIRouter(tags=["Places"])

_geocode_lock = asyncio.Lock()


@router.get("/profile", response_model=ProfileOut)
async def get_profile(user: CurrentUser):
    res = (
        get_service_client().table("users")
        .select("home_name, home_address, home_lat, home_lng, default_buffer_minutes, default_travel_mode")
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
async def create_place(
    body: PlaceIn,
    user: CurrentUser,
    idempotency_key: str | None = Header(default=None, alias="Idempotency-Key", max_length=64),
):
    async def handler():
        db = get_service_client()
        try:
            res = db.table("places").insert(
                {"user_id": user["sub"], **body.model_dump()}
            ).execute()
            return res.data[0]
        except Exception as exc:
            # Same place name again for this user (places_user_name_uniq,
            # migration 006): return the existing row instead of a duplicate.
            if getattr(exc, "code", None) == "23505":
                existing = (
                    db.table("places").select("id, name, address, lat, lng")
                    .eq("user_id", user["sub"]).ilike("name", body.name.strip())
                    .execute().data
                )
                if existing:
                    return existing[0]
            raise

    return await run_once(user["sub"], "places", idempotency_key, body.model_dump(), handler)


CONFIRM_PHRASE = "DELETE SAVED DATA"


@router.delete("/data/saved")
async def delete_saved_data(
    user: CurrentUser,
    x_confirm: str | None = Header(default=None, alias="X-Confirm-Delete"),
):
    """Deletes only the caller's saved places and category settings, atomically.

    Needs the exact confirmation phrase in X-Confirm-Delete. Uses the
    owner-scoped delete_saved_data database function (migration 003), so both
    tables change together or not at all. Home address, synced calendar events,
    the Google calendar connection and the sign-in account are not touched.
    """
    if x_confirm != CONFIRM_PHRASE:
        raise HTTPException(status_code=400, detail="Confirmation phrase missing or wrong.")
    logging.getLogger(__name__).warning("saved data deletion requested by an authenticated user")
    try:
        await asyncio.to_thread(delete_saved_data_atomic, get_service_client(), user["sub"])
    except CapabilityOff:
        raise HTTPException(status_code=503, detail="Deleting saved data is not available yet.")
    except Exception:
        raise HTTPException(status_code=500, detail="Could not delete saved data. Nothing was changed. Try again.")
    return {"deleted": True}

@router.delete("/places/{place_id}", status_code=204)
async def delete_place(place_id: UUID, user: CurrentUser):
    try:
        get_service_client().table("places").delete() \
            .eq("id", str(place_id)).eq("user_id", user["sub"]).execute()
    except Exception as exc:  # classify only the known FK case, re-raise the rest
        if getattr(exc, "code", None) == "23503":
            logging.getLogger(__name__).warning(
                "place delete blocked by foreign key (code 23503), place_id=%s", place_id)
            raise HTTPException(
                status_code=409,
                detail="This place is still used by other saved data.") from exc
        logging.getLogger(__name__).error(
            "place delete failed: %s code=%s", type(exc).__name__, getattr(exc, "code", None))
        raise HTTPException(
            status_code=500,
            detail="Couldn't confirm the delete. Refresh to check before trying again.") from exc


@router.get("/places/search", response_model=list[GeocodeResult])
async def search_address(
    user: CurrentUser,
    q: str = Query(min_length=3, max_length=200),
    settings: Settings = Depends(get_settings),
):
    """Address search for the 'add place' / 'set home' screens.

    TomTom Search is the primary source (fast, no rate lock). OpenStreetMap
    Nominatim is the fallback when TomTom is not configured, over budget or down.
    Both are biased toward the saved home when there is one: an unbounded global
    search ranks distant same-named places above the ones around the user.
    """
    bias = None
    home = (
        get_service_client().table("users").select("home_lat, home_lng")
        .eq("id", user["sub"]).execute()
    )
    if home.data and home.data[0].get("home_lat") is not None and home.data[0].get("home_lng") is not None:
        bias = (float(home.data[0]["home_lat"]), float(home.data[0]["home_lng"]))
    results = await _tomtom_search(q, settings, bias, user["sub"])
    if results is not None:
        return results
    return await _nominatim_search(q, bias)


# Precise hits first: a point address or named place is an exact destination, an
# area-level hit (municipality, neighbourhood) is only a centroid.
_TOMTOM_TYPE_RANK = {
    "Point Address": 0, "POI": 0, "Address Range": 1,
    "Street": 2, "Cross Street": 2, "Geography": 3,
}


def _tomtom_name(h: dict) -> str | None:
    """'Shop name, street address' for POIs, else the plain freeform address."""
    addr = h.get("address", {}).get("freeformAddress")
    if not addr or not h.get("position"):
        return None
    poi = h.get("poi", {}).get("name")
    return f"{poi}, {addr}" if poi and poi.lower() not in addr.lower() else addr


async def _tomtom_search(
    q: str, settings: Settings, bias: tuple[float, float] | None = None, user_id: str = "",
) -> list[GeocodeResult] | None:
    """Fuzzy place search via TomTom. None means 'could not serve': caller falls back."""
    if not settings.tomtom_api_key:
        return None
    try:
        spend = usage.reserve_user_call(
            get_service_client(), user_id,
            settings.tomtom_user_daily_limit, settings.tomtom_monthly_limit,
        )
    except usage.BudgetUnavailable:
        return None
    if spend != usage.OK:
        return None  # this account's daily allowance or the monthly budget is used up
    params = {"key": settings.tomtom_api_key, "limit": 8, "typeahead": "true"}
    if bias is not None:
        params["geoBias"] = f"{bias[0]},{bias[1]}"
    try:
        async with httpx.AsyncClient(timeout=10) as client:
            resp = await client.get(
                "https://api.tomtom.com/search/2/search/" + urllib.parse.quote(q) + ".json",
                params=params,
            )
    except httpx.HTTPError:
        return None
    if resp.status_code != 200:
        return None
    try:
        hits = resp.json().get("results", [])
        hits = sorted(hits, key=lambda h: _TOMTOM_TYPE_RANK.get(h.get("type"), 1))
        out = []
        for h in hits:
            name = _tomtom_name(h)
            if name:
                out.append(GeocodeResult(
                    display_name=name,
                    lat=float(h["position"]["lat"]), lng=float(h["position"]["lon"]),
                ))
        return out
    except (ValueError, KeyError, TypeError):
        return None


async def _nominatim_search(q: str, bias: tuple[float, float] | None = None) -> list[GeocodeResult]:
    params = {"q": q, "format": "json", "limit": 8}
    if bias is not None:
        # Prefer (not restrict to) results near home: ~55 km box around it.
        params["viewbox"] = f"{bias[1]-0.5},{bias[0]+0.5},{bias[1]+0.5},{bias[0]-0.5}"
    async with _geocode_lock:  # Nominatim allows 1 request per second
        async with httpx.AsyncClient(timeout=15) as client:
            resp = await client.get(
                "https://nominatim.openstreetmap.org/search",
                params=params,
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


@router.put("/profile/travel-mode", response_model=ProfileOut)
async def set_preferred_mode(body: TravelModeIn, user: CurrentUser):
    get_service_client().table("users").update(body.model_dump()).eq("id", user["sub"]).execute()
    return await get_profile(user)
