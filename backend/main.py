"""
main.py — FastAPI application entry point.

Registers all routers and configures CORS.
Run with: uvicorn main:app --reload
"""

from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware

from app.core.config import get_settings
from app.core.ratelimit import RateLimitMiddleware
from app.api.auth import router as auth_router
from app.api.calendar import router as calendar_router
from app.api.preferences import router as preferences_router
from app.api.places import router as places_router
from app.api.dispatch import router as dispatch_router

settings = get_settings()

app = FastAPI(
    title="Waypoint Smart Dispatcher",
    description="Location-aware scheduling and routing backend.",
    version="0.1.0",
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
    """Simple health check endpoint."""
    return {"status": "ok", "service": "waypoint-backend"}
