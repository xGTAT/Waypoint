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
import anyio
from jose import JWTError, jwt

from app.core.config import Settings, get_settings


# ── JWT Validation ─────────────────────────────────────────────────────────

_bearer_scheme = HTTPBearer()
_jwks_cache: dict = {"keys": None, "fetched_at": 0.0}
_JWKS_TTL_S = 3600  # re-read the project's public signing keys hourly

# This project signs ES256. HS256 is deliberately absent: accepting a symmetric algorithm
# alongside an asymmetric key is what makes algorithm-confusion forgery possible.
_ALGORITHMS = ["ES256", "RS256"]


def _jwks_keys(settings: Settings) -> list:
    """Fetch (and cache for an hour) the Supabase project's public JWKS."""
    import time

    import httpx

    now = time.time()
    if _jwks_cache["keys"] is not None and now - _jwks_cache["fetched_at"] < _JWKS_TTL_S:
        return _jwks_cache["keys"]
    url = settings.supabase_url.rstrip("/") + "/auth/v1/.well-known/jwks.json"
    resp = httpx.get(url, timeout=5.0)
    resp.raise_for_status()
    keys = resp.json().get("keys", [])
    _jwks_cache["keys"] = keys
    _jwks_cache["fetched_at"] = now
    return keys


def _jwks_fresh() -> bool:
    import time

    return _jwks_cache["keys"] is not None and time.time() - _jwks_cache["fetched_at"] < _JWKS_TTL_S


async def verify_local_token(token: str, settings: Settings) -> dict | None:
    """Verify a token against the cached JWKS only, without asking Supabase.

    The request limiter uses this to tell a signed-in caller from an anonymous one. None
    means "not verified here": the request is then counted against its IP, and
    get_current_user still makes the real authentication decision.
    """
    try:
        header = jwt.get_unverified_header(token)
    except JWTError:
        return None
    if not header or not header.get("kid"):
        return None
    try:
        keys = _jwks_cache["keys"] if _jwks_fresh() else await anyio.to_thread.run_sync(_jwks_keys, settings)
    except Exception:  # noqa: BLE001 - JWKS unreachable: treat as anonymous here
        return None
    jwk = next((k for k in keys if k.get("kid") == header["kid"]), None)
    if not jwk:
        logging.getLogger("waypoint.auth").warning(
            "jwks_verify_failed local-check stage=key_lookup error=NoMatchingKey kid=%s",
            header.get("kid"),
        )
        return None
    try:
        payload = jwt.decode(token, jwk, algorithms=_ALGORITHMS, audience="authenticated")
    except Exception as exc:  # noqa: BLE001 - bad signature, expiry, audience
        logging.getLogger("waypoint.auth").warning(
            "jwks_verify_failed local-check stage=decode error=%s: %s", type(exc).__name__, exc
        )
        return None
    return payload if payload.get("sub") else None



from app.core.database import get_service_client

async def get_current_user(
    credentials: Annotated[HTTPAuthorizationCredentials, Depends(_bearer_scheme)],
    settings: Annotated[Settings, Depends(get_settings)],
) -> dict:
    """
    FastAPI dependency: extracts the JWT from the Authorization header,
    verifies it via Supabase service client, and returns the payload.
    """
    token = credentials.credentials
    # Fast path: verify the JWT locally against the project's cached JWKS.
    # Newer Supabase projects sign access tokens asymmetrically (this project:
    # ES256 via /auth/v1/.well-known/jwks.json), so a shared HS256 secret cannot
    # verify them. The JWKS fetch happens at most once an hour; the remote
    # get_user fallback below stays as the safety net (and covers revocation).
    try:
        header = jwt.get_unverified_header(token)
    except JWTError:
        header = None
    if header and header.get("kid"):
        stage = "jwks_fetch"
        try:
            keys = await anyio.to_thread.run_sync(_jwks_keys, settings)
            stage = "key_lookup"
            jwk = next((k for k in keys if k.get("kid") == header["kid"]), None)
            if not jwk:
                logging.getLogger("waypoint.auth").warning(
                    "jwks_verify_failed local-check stage=key_lookup error=NoMatchingKey kid=%s",
                    header.get("kid"),
                )
            else:
                stage = "decode"
                payload = jwt.decode(
                    token, jwk,
                    algorithms=_ALGORITHMS, audience="authenticated",
                )
                if payload.get("sub"):
                    return {"sub": payload["sub"], "email": payload.get("email")}
                logging.getLogger("waypoint.auth").warning(
                    "jwks_verify_failed local-check stage=claims error=NoSubject",
                )
        except Exception as exc:
            logging.getLogger("waypoint.auth").warning(
                "jwks_verify_failed local-check stage=%s error=%s: %s",
                stage, type(exc).__name__, exc,
            )
            # JWKS unavailable or token rejected: let the remote check decide
    elif header:
        logging.getLogger("waypoint.auth").warning(
            "jwks_verify_failed local-check stage=header error=NoKid alg=%s",
            header.get("alg"),
        )
    try:
        supabase = get_service_client()
        # Securely verify the token by fetching the user from Supabase
        user_response = supabase.auth.get_user(token)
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
