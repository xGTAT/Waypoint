"""
app/models/auth.py — Pydantic schemas for authentication endpoints.
"""

from pydantic import BaseModel


class GoogleTokenRequest(BaseModel):
    """Request body for POST /auth/save-google-token."""
    provider_refresh_token: str


class GoogleTokenResponse(BaseModel):
    """Response confirming the token was saved."""
    message: str = "Google Calendar token saved successfully."
