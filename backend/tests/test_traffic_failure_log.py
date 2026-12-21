"""A refused live-traffic call must say why in the log, without the key.

The bug this pins: /dispatch/plan answered 503 "Live traffic is unavailable right now." and
Render's log held only the access line, because the TomTom failure was never logged and the
`waypoint.*` loggers had no handler, so a logged line would have been dropped anyway.
"""
import asyncio
import logging

import httpx
import pytest

from app.core import logging_setup
from app.services.routing import RoutingError, fetch_routes

KEY = "tomtom-test-key-do-not-log"


def _client(status: int, body: str) -> httpx.AsyncClient:
    def handler(request: httpx.Request) -> httpx.Response:
        return httpx.Response(status, text=body)
    return httpx.AsyncClient(transport=httpx.MockTransport(handler))


def test_a_refused_call_logs_the_status_and_the_provider_reason(caplog):
    body = '{"detailedError":{"code":"FORBIDDEN","message":"You are not entitled to this product"}}'
    with caplog.at_level(logging.WARNING, logger="waypoint.routing"):
        with pytest.raises(RoutingError):
            asyncio.run(fetch_routes(KEY, (18.52, 73.85), (18.56, 73.91), client=_client(403, body)))
    line = "\n".join(r.getMessage() for r in caplog.records if "traffic_call_failed" in r.getMessage())
    assert "status=403" in line, line
    assert "not entitled" in line, line
    assert KEY not in line, "the key must never reach the log"


def test_the_provider_body_cannot_leak_the_key_even_if_it_echoes_it(caplog):
    with caplog.at_level(logging.WARNING, logger="waypoint.routing"):
        with pytest.raises(RoutingError):
            asyncio.run(fetch_routes(KEY, (18.52, 73.85), (18.56, 73.91), client=_client(400, f"bad key {KEY}")))
    line = "\n".join(r.getMessage() for r in caplog.records)
    assert "status=400" in line
    assert KEY not in line


def test_a_missing_key_is_logged_as_its_own_state(caplog):
    with caplog.at_level(logging.WARNING, logger="waypoint.routing"):
        with pytest.raises(RoutingError):
            asyncio.run(fetch_routes("", (18.52, 73.85), (18.56, 73.91)))
    line = "\n".join(r.getMessage() for r in caplog.records if "traffic_call_failed" in r.getMessage())
    assert "status=missing_key" in line, line


def test_the_service_loggers_get_a_handler_so_their_lines_are_not_dropped():
    logging_setup.configure()
    assert logging.getLogger("waypoint").handlers or logging.getLogger().handlers
