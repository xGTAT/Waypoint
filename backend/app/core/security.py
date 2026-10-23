"""
app/core/security.py — JWT validation and AES-256 token encryption.

- get_current_user(): FastAPI dependency that validates the Supabase JWT
  from the Authorization header and returns the decoded claims.
- encrypt_token() / decrypt_token(): AES-256-GCM for encrypting Google
  OAuth refresh tokens before storing them in the database.
"""

import base64
import logging
import os
from typing import Annotated

from cryptography.hazmat.primitives.ciphers.aead import AESGCM
from fastapi import Depends, HTTPException, status
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from jose import JWTError, jwt

from app.core.config import Settings, get_settings


# ── JWT Validation ─────────────────────────────────────────────────────────

_bearer_scheme = HTTPBearer()

from app.core.database import get_service_client

async def get_current_user(
    credentials: Annotated[HTTPAuthorizationCredentials, Depends(_bearer_scheme)],
    settings: Annotated[Settings, Depends(get_settings)],
) -> dict:
    """
    FastAPI dependency: extracts the JWT from the Authorization header,
    verifies it via Supabase service client, and returns the payload.
    """
    try:
        supabase = get_service_client()
        # Securely verify the token by fetching the user from Supabase
        user_response = supabase.auth.get_user(credentials.credentials)
        if not user_response or not user_response.user:
            raise ValueError("No user found")
            
        # Return a payload similar to what jwt.decode returned
        return {
            "sub": user_response.user.id,
            "email": user_response.user.email,
        }
    except Exception as exc:
        logging.getLogger("waypoint.auth").warning("JWT verification failed (%s)", type(exc).__name__)
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail=f"Invalid or expired token",
            headers={"WWW-Authenticate": "Bearer"},
        )


# Type alias for cleaner endpoint signatures
CurrentUser = Annotated[dict, Depends(get_current_user)]


# ── AES-256-GCM Token Encryption ──────────────────────────────────────────

def _get_aes_key(settings: Settings) -> bytes:
    """Convert the hex ENCRYPTION_KEY env var to a 32-byte key."""
    key_bytes = bytes.fromhex(settings.encryption_key)
    if len(key_bytes) != 32:
        raise ValueError("ENCRYPTION_KEY must be a 64-character hex string (32 bytes).")
    return key_bytes


def encrypt_token(plaintext: str, settings: Settings) -> str:
    """
    Encrypt a Google OAuth refresh token with AES-256-GCM.
    Returns a base64url-encoded string containing the 12-byte nonce + ciphertext.
    """
    key = _get_aes_key(settings)
    aesgcm = AESGCM(key)
    nonce = os.urandom(12)
    ciphertext = aesgcm.encrypt(nonce, plaintext.encode(), None)
    return base64.urlsafe_b64encode(nonce + ciphertext).decode()


class TokenUnreadable(ValueError):
    """The stored token cannot be decrypted: the key changed or the stored value is damaged."""


def decrypt_token(encrypted: str, settings: Settings) -> str:
    """
    Decrypt a previously encrypted Google OAuth refresh token.
    Raises TokenUnreadable (a ValueError) on tampered data or a different key.
    """
    key = _get_aes_key(settings)
    aesgcm = AESGCM(key)
    try:
        raw = base64.urlsafe_b64decode(encrypted.encode())
        nonce, ciphertext = raw[:12], raw[12:]
        return aesgcm.decrypt(nonce, ciphertext, None).decode()
    except Exception as exc:  # InvalidTag, bad base64, short input, bad utf-8
        raise TokenUnreadable(type(exc).__name__) from None
