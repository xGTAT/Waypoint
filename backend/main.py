"""
main.py — FastAPI application entry point.

Registers all routers and configures CORS.
Run with: uvicorn main:app --reload
"""

import asyncio
import logging
from contextlib import asynccontextmanager

from fastapi import Depends, FastAPI
from fastapi.middleware.cors import CORSMiddleware

from app.core import logging_setup, selfcheck
from app.core.config import get_settings
from app.core.ratelimit import RateLimitMiddleware
from app.core.security import get_current_user
from app.api.auth import router as auth_router
from app.api.calendar import router as calendar_router
from app.api.preferences import router as preferences_router
from app.api.places import router as places_router
from app.api.dispatch import router as dispatch_router

logging_setup.configure()
settings = get_settings()
log = logging.getLogger("waypoint.startup")


@asynccontextmanager
async def lifespan(app: FastAPI):
    """Startup hook: prove the Supabase service key is accepted, then serve.

    The self-check reports and never raises, so a Supabase problem cannot keep the service
    from starting. A boot failure here would become a Render restart loop, which is worse
    than the problem it is reporting.
    """
    try:
        await asyncio.to_thread(selfcheck.startup_check)
    except Exception:  # noqa: BLE001 - startup must survive a broken check
        log.exception("Startup self-check raised; continuing startup")
    yield


app = FastAPI(
    title="Waypoint Smart Dispatcher",
    description="Location-aware scheduling and routing backend.",
    version="0.1.0",
    lifespan=lifespan,
)

# ── Request limiting ───────────────────────────────────────────────────────
# Added before CORS so CORS stays the outermost layer: a 429 then still carries the
# CORS headers a browser frontend needs to read it.
app.add_middleware(RateLimitMiddleware)

# ── CORS ───────────────────────────────────────────────────────────────────
# Allow the mobile app and any dev frontends to call the API.
app.add_middleware(
    CORSMiddleware,
    allow_origins=settings.allowed_origins.split(","),
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

# ── Routers ────────────────────────────────────────────────────────────────
app.include_router(auth_router)
app.include_router(calendar_router)
app.include_router(preferences_router)
app.include_router(places_router)
app.include_router(dispatch_router)


@app.get("/health", tags=["Health"])
async def health_check():
    """Liveness probe, and nothing else.

    Deliberately tiny: Render probes this every few seconds, and an external keep-alive cron
    reads it too. cron-job.org aborts a job once a response body passes 64 KB and reports it as
    a failure, so this endpoint must never grow a diagnostic payload. Anything richer belongs on
    /health/details.
    """
    return {"status": "ok"}


@app.get("/health/details", tags=["Health"], dependencies=[Depends(get_current_user)])
async def health_details():
    """Diagnostic view of the last Supabase self-check. Never 500s. Requires a signed-in user.

    Always 200, whatever Supabase is doing. The `supabase` field reports the last self-check —
    "ok" when the service key was accepted, "error" when it was not — so a broken key is visible
    here instead of only on the phone.

    Behind auth on purpose: an anonymous route that reports whether the service can reach its
    database tells a stranger something about our infrastructure for no benefit. Nothing in the
    Android app calls it; it exists for an operator looking at the service.
    """
    try:
        supabase_status = await asyncio.to_thread(selfcheck.status)
    except Exception:  # noqa: BLE001 - must answer no matter what
        log.exception("Health self-check raised; reporting error")
        supabase_status = "error"
    return {"status": "ok", "service": "waypoint-backend", "supabase": supabase_status}
