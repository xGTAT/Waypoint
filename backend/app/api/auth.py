"""
app/api/auth.py — Authentication endpoints.

Handles saving the Google OAuth refresh token that the mobile app
receives after Supabase Google Sign-In.
"""

from fastapi import APIRouter, Depends

from app.core.config import Settings, get_settings
from app.core.database import get_service_client
from app.core.security import CurrentUser, encrypt_token
from app.models.auth import GoogleTokenRequest, GoogleTokenResponse

router = APIRouter(prefix="/auth", tags=["Authentication"])


@router.post("/save-google-token", response_model=GoogleTokenResponse)
async def save_google_token(
    body: GoogleTokenRequest,
    user: CurrentUser,
    settings: Settings = Depends(get_settings),
):
    """
    Save the Google OAuth refresh token for the authenticated user.

    The mobile app calls this immediately after Google Sign-In to hand off
    the provider_refresh_token. We encrypt it with AES-256 before storing.
    """
    user_id = user["sub"]

    # Encrypt the refresh token before storing it in the database
    encrypted = encrypt_token(body.provider_refresh_token, settings)

    # Use the service client (bypasses RLS) to write to the users table
    client = get_service_client()
    client.table("users").update(
        {"google_cal_token": encrypted}
    ).eq("id", user_id).execute()

    return GoogleTokenResponse()
