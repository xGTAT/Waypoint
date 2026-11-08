"""
app/api/auth.py — Authentication endpoints.

Handles saving the Google OAuth refresh token that the mobile app
hands off after sign-in, from either of the two supported flows:
  - web OAuth via Supabase (app sends the session's provider_refresh_token), or
  - native Android sign-in (app sends a one-time server auth code that this
    endpoint exchanges with Google for a refresh token).
"""

import httpx
from fastapi import APIRouter, Depends, HTTPException

from app.core.config import Settings, get_settings
from app.core.database import get_service_client
from app.core.security import CurrentUser, encrypt_token
from app.models.auth import GoogleTokenRequest, GoogleTokenResponse

router = APIRouter(prefix="/auth", tags=["Authentication"])

GOOGLE_TOKEN_URL = "https://oauth2.googleapis.com/token"


async def exchange_server_auth_code(code: str, settings: Settings) -> dict:
    """Swap an Android offline-access server auth code for Google tokens.

    The code comes from AuthorizationClient.requestOfflineAccess(webClientId),
    so it is exchanged with the WEB OAuth client credentials and an empty
    redirect_uri, per Google's Android offline-access docs.
    """
    async with httpx.AsyncClient(timeout=15) as client:
        resp = await client.post(
            GOOGLE_TOKEN_URL,
            data={
                "code": code,
                "client_id": settings.google_client_id,
                "client_secret": settings.google_client_secret,
                "grant_type": "authorization_code",
                "redirect_uri": "",
            },
        )
    if resp.status_code != 200:
        try:
            reason = resp.json().get("error", "unknown_error")
        except ValueError:
            reason = "unknown_error"
        raise HTTPException(
            status_code=502,
            detail=f"Google rejected the authorization code ({reason}).",
        )
    return resp.json()


def _store_refresh_token(user_id: str, refresh_token: str, settings: Settings) -> None:
    """Encrypt and store a Google refresh token for a user."""
    encrypted = encrypt_token(refresh_token, settings)
    client = get_service_client()
    client.table("users").update(
        {"google_cal_token": encrypted}
    ).eq("id", user_id).execute()


def _has_stored_token(user_id: str) -> bool:
    client = get_service_client()
    rows = (
        client.table("users").select("google_cal_token").eq("id", user_id).execute()
    )
    return bool(rows.data) and bool(rows.data[0].get("google_cal_token"))


@router.post("/save-google-token", response_model=GoogleTokenResponse)
async def save_google_token(
    body: GoogleTokenRequest,
    user: CurrentUser,
    settings: Settings = Depends(get_settings),
):
    """
    Save the Google OAuth refresh token for the authenticated user.

    The mobile app calls this immediately after Google Sign-In to hand off
    either the session's provider_refresh_token (web flow) or a one-time
    server_auth_code (native Android flow). We encrypt with AES-256 before
    storing.
    """
    user_id = user["sub"]

    if body.provider_refresh_token:
        _store_refresh_token(user_id, body.provider_refresh_token, settings)
        return GoogleTokenResponse()

    # Native flow: exchange the one-time code for Google tokens.
    tokens = await exchange_server_auth_code(body.server_auth_code, settings)
    refresh_token = tokens.get("refresh_token")
    if refresh_token:
        _store_refresh_token(user_id, refresh_token, settings)
        return GoogleTokenResponse()

    # Google only returns a refresh token on first consent (or forced consent).
    # A returning user may already have one stored from an earlier sign-in.
    if _has_stored_token(user_id):
        return GoogleTokenResponse(message="Google Calendar already connected.")
    raise HTTPException(
        status_code=400,
        detail="Google did not return a refresh token and none is stored. "
        "Sign in again and grant offline calendar access.",
    )
