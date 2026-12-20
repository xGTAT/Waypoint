"""app/core/ratelimit.py — sliding-window request limiter in front of every route.

Keyed by the signed-in user id when the request carries a token that verifies against the
project's JWKS, and by client IP otherwise. A refusal is a 429 with Retry-After.

The counters live in this process only: they reset on a cold start and are not shared
between instances. That is enough to stop a flood on one free instance, and it is not the
guarantee that a single account cannot drain the shared TomTom budget — that is the durable
per-user daily cap counted in the database (app/services/usage.py, migration 011).
"""

import time
from collections import deque

from starlette.responses import JSONResponse

WINDOW_S = 60
MAX_TRACKED_KEYS = 20_000
# Render's own health probe hits /health every few seconds. It does no database or TomTom
# work, and refusing it would make Render mark the service unhealthy and restart it.
EXEMPT_PATHS = frozenset({"/health"})

_buckets: dict[str, deque] = {}
_last_sweep = 0.0


def _sweep(now: float) -> None:
    """Drop windows that have gone quiet, and cap the table so it cannot grow without bound."""
    global _last_sweep
    if now - _last_sweep < WINDOW_S:
        return
    _last_sweep = now
    for key in [k for k, hits in _buckets.items() if not hits or now - hits[-1] >= WINDOW_S]:
        _buckets.pop(key, None)
    if len(_buckets) > MAX_TRACKED_KEYS:
        excess = len(_buckets) - MAX_TRACKED_KEYS
        for key in sorted(_buckets, key=lambda k: _buckets[k][-1])[:excess]:
            _buckets.pop(key, None)


def hit(key: str, limit: int, now: float | None = None) -> tuple[bool, int]:
    """Count one request against `key`. Returns (allowed, seconds_until_a_slot_frees)."""
    now = time.monotonic() if now is None else now
    _sweep(now)
    hits = _buckets.setdefault(key, deque())
    while hits and now - hits[0] >= WINDOW_S:
        hits.popleft()
    if len(hits) >= limit:
        return False, max(1, int(WINDOW_S - (now - hits[0])) + 1)
    hits.append(now)
    return True, 0


def reset() -> None:
    """Forget every counter (used by tests)."""
    global _last_sweep
    _buckets.clear()
    _last_sweep = 0.0


def client_ip(scope) -> str:
    """The caller's address.

    Behind Render's edge the original client is the last X-Forwarded-For entry: the edge
    appends the address it saw, so a caller that invents earlier entries cannot pick its own
    bucket. Without the header we use the socket peer.
    """
    for name, value in scope.get("headers") or []:
        if name == b"x-forwarded-for":
            try:
                last = value.decode("latin-1").split(",")[-1].strip()
            except Exception:  # noqa: BLE001 - a malformed header is just "unknown"
                last = ""
            if last:
                return last
    client = scope.get("client")
    return client[0] if client else "unknown"


class RateLimitMiddleware:
    """One sliding window per identity, in front of every route."""

    def __init__(self, app):
        self.app = app

    async def __call__(self, scope, receive, send):
        if scope.get("type") != "http" or scope.get("path") in EXEMPT_PATHS:
            await self.app(scope, receive, send)
            return

        from app.core.config import get_settings
        from app.core.security import verify_local_token

        settings = get_settings()
        limit = settings.rate_limit_anon_per_minute
        identity = None
        for name, value in scope.get("headers") or []:
            if name == b"authorization":
                raw = value.decode("latin-1")
                if raw[:7].lower() == "bearer ":
                    payload = await verify_local_token(raw[7:].strip(), settings)
                    if payload and payload.get("sub"):
                        identity = "user:" + str(payload["sub"])
                        limit = settings.rate_limit_user_per_minute
                break

        allowed, retry_after = hit(identity or "ip:" + client_ip(scope), limit)
        if not allowed:
            response = JSONResponse(
                {"detail": "Too many requests. Slow down and try again in a moment."},
                status_code=429,
                headers={"Retry-After": str(retry_after)},
            )
            await response(scope, receive, send)
            return
        await self.app(scope, receive, send)
