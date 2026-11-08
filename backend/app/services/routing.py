"""
app/services/routing.py - TomTom Routing API (v1 calculateRoute) client.

Used for: live-traffic travel time, and alternative routes (maxAlternatives).
The API key stays on the server; the Android app never sees it.
"""

from datetime import datetime

import httpx

from app.services.dispatch import RouteOption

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
        # Do not echo the URL (it contains the key).
        raise RoutingError(f"TomTom routing failed: HTTP {resp.status_code}")
    return parse_routes(resp.json())
