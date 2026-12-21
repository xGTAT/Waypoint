"""
app/services/routing.py - TomTom Routing API (v1 calculateRoute) client.

Used for: live-traffic travel time, and alternative routes (maxAlternatives).
The API key stays on the server; the Android app never sees it.
"""

import logging
from datetime import datetime

import httpx

from app.services.dispatch import RouteOption

log = logging.getLogger("waypoint.routing")


def _redact(text: str, api_key: str, limit: int = 300) -> str:
    """A short, key-free copy of a provider body for the log.

    TomTom's error bodies name the reason (invalid key, not entitled to the product, quota
    spent) and never carry the key, but the key is stripped anyway so a log line can never
    leak it, whatever the provider decides to echo.
    """
    body = (text or "").replace(api_key, "***") if api_key else (text or "")
    return " ".join(body.split())[:limit]

TOMTOM_ROUTE_URL = "https://api.tomtom.com/routing/1/calculateRoute/{origin}:{dest}/json"


class RoutingError(Exception):
    pass


def parse_routes(payload: dict) -> list[RouteOption]:
    routes = []
    for i, r in enumerate(payload.get("routes", [])):
        s = r["summary"]
        pts = []
        for leg in r.get("legs", []):
            pts.extend((p["latitude"], p["longitude"]) for p in leg.get("points", []))
        travel = int(s["travelTimeInSeconds"])
        free = int(s.get("noTrafficTravelTimeInSeconds", travel - s.get("trafficDelayInSeconds", 0)))
        routes.append(
            RouteOption(
                index=i,
                label="Usual route" if i == 0 else f"Alternative {i}",
                distance_m=int(s["lengthInMeters"]),
                travel_s=travel,
                free_flow_s=free,
                delay_s=int(s.get("trafficDelayInSeconds", 0)),
                points=pts,
            )
        )
    return routes


async def fetch_routes(
    api_key: str,
    origin: tuple[float, float],
    dest: tuple[float, float],
    *,
    arrive_at: datetime | None = None,
    depart_at: datetime | None = None,
    alternatives: int = 2,
    travel_mode: str = "car",
    client: httpx.AsyncClient | None = None,
) -> list[RouteOption]:
    if travel_mode not in {"car", "bicycle", "pedestrian"}:
        raise RoutingError("Unsupported road travel mode")
    if arrive_at is not None and depart_at is not None:
        raise RoutingError("Specify only one routing time")
    if not api_key:
        log.warning("traffic_call_failed provider=tomtom status=missing_key detail=TOMTOM_API_KEY is not set")
        raise RoutingError("TOMTOM_API_KEY is not configured")
    url = TOMTOM_ROUTE_URL.format(
        origin=f"{origin[0]},{origin[1]}", dest=f"{dest[0]},{dest[1]}"
    )
    params = {
        "key": api_key,
        "traffic": "true",
        "travelMode": travel_mode,
        "maxAlternatives": alternatives,
        "computeTravelTimeFor": "all",
        "routeRepresentation": "polyline",
    }
    if arrive_at is not None:
        params["arriveAt"] = arrive_at.isoformat()
    if depart_at is not None:
        params["departAt"] = depart_at.isoformat()
    own = client is None
    client = client or httpx.AsyncClient(timeout=15)
    try:
        resp = await client.get(url, params=params)
    finally:
        if own:
            await client.aclose()
    if resp.status_code != 200:
        # Never echo the URL (it contains the key); the redacted body carries the reason.
        log.warning(
            "traffic_call_failed provider=tomtom status=%s mode=%s detail=%s",
            resp.status_code, travel_mode, _redact(resp.text, api_key),
        )
        raise RoutingError(f"TomTom routing failed: HTTP {resp.status_code}")
    return parse_routes(resp.json())
