"""
app/api/auth.py — Authentication endpoints.

Handles saving the Google OAuth refresh token that the mobile app
hands off after sign-in, from either of the two supported flows:
  - web OAuth via Supabase (app sends the session's provider_refresh_token), or
  - native Android sign-in (app sends a one-time server auth code that this
    endpoint exchanges with Google for a refresh token).
"""

import logging

import httpx
from fastapi import APIRouter, Depends, HTTPException

from app.core.config import Settings, get_settings
from app.core.database import get_service_client
from app.core.security import CurrentUser, encrypt_token
from app.models.auth import GoogleTokenRequest, GoogleTokenResponse

router = APIRouter(prefix="/auth", tags=["Authentication"])

log = logging.getLogger("waypoint.auth")

GOOGLE_TOKEN_URL = "https://oauth2.googleapis.com/token"


async def exchange_server_auth_code(code: str, settings: Settings) -> dict:
    """Swap an Android offline-access server auth code for Google tokens.

    The code comes from AuthorizationClient.requestOfflineAccess(webClientId),
    so it is exchanged with the WEB OAuth client credentials and an empty
    redirect_uri, per Google's Android offline-access docs.
    """
    try:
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
    except httpx.HTTPError as exc:
        # Google unreachable, timed out or reset mid-request. Not a code problem, and it used
        # to reach the app as a bare 500 with nothing in the log to explain it.
        log.warning(
            "google_token_exchange_failed stage=request error=%s client_id=%s",
            type(exc).__name__,
            settings.google_client_id,
        )
        raise HTTPException(
            status_code=502,
            detail="Could not reach Google to exchange the authorization code.",
        ) from exc

    if resp.status_code != 200:
        try:
            payload = resp.json()
        except ValueError:
            payload = {}
        reason = payload.get("error") or "unknown_error"
        description = payload.get("error_description") or ""
        # Greppable in Render's logs: `google_token_exchange_failed` finds every failed
        # exchange, and the line carries Google's own error code and description plus the
        # client id that was used, so a wrong client/secret pair (`invalid_client`) and an
        # unusable code (`invalid_grant`) can be told apart instead of guessed at. The client
        # secret is never logged.
        log.warning(
            "google_token_exchange_failed status=%s error=%s description=%s client_id=%s",
            resp.status_code,
            reason,
            description,
            settings.google_client_id,
        )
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
    # Google only hands back a refresh token on a first consent, so this line also records the
    # case that leaves the app asking for a fresh sign-in: the exchange worked and there was
    # no refresh token to keep.
    log.info(
        "google_token_exchange_ok user_id=%s refresh_token=%s",
        user_id,
        "yes" if refresh_token else "no",
    )
    if refresh_token:
        _store_refresh_token(user_id, refresh_token, settings)
        log.info("google_token_saved user_id=%s", user_id)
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
