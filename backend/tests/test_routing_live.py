"""Live TomTom test. Skipped unless TOMTOM_API_KEY is set in the environment."""
import os
import asyncio
import pytest

from app.services.routing import fetch_routes

KEY = os.environ.get("TOMTOM_API_KEY", "")


@pytest.mark.skipif(not KEY, reason="TOMTOM_API_KEY not set")
def test_live_routes_pune():
    routes = asyncio.run(fetch_routes(KEY, (18.5204, 73.8567), (18.5679, 73.9143)))
    assert len(routes) >= 1
    r = routes[0]
    assert r.travel_s > 0 and r.free_flow_s > 0 and r.distance_m > 1000
    assert len(r.points) > 10
