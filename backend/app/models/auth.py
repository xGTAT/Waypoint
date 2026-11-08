"""
app/models/auth.py — Pydantic schemas for authentication endpoints.
"""

from pydantic import BaseModel, model_validator


class GoogleTokenRequest(BaseModel):
    """Request body for POST /auth/save-google-token.

    Two supported hand-offs:
      - provider_refresh_token: the Google refresh token from the Supabase web
        OAuth session (original flow, still used by older app builds).
      - server_auth_code: the one-time code from Android's native
        AuthorizationClient offline-access flow. The backend exchanges it with
        Google for a refresh token.
    """
    provider_refresh_token: str | None = None
    server_auth_code: str | None = None

    @model_validator(mode="after")
    def _one_required(self):
        if not self.provider_refresh_token and not self.server_auth_code:
            raise ValueError("provider_refresh_token or server_auth_code is required")
        return self


class GoogleTokenResponse(BaseModel):
    """Response confirming the token was saved."""
    message: str = "Google Calendar token saved successfully."
