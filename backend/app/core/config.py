"""
app/core/config.py — Central settings loaded from environment variables.
Uses pydantic-settings for type-validated configuration at startup.
"""

from functools import lru_cache
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(
        env_file=".env",
        env_file_encoding="utf-8",
        case_sensitive=False,
    )

    # ── Supabase ───────────────────────────────────────────
    supabase_url: str
    supabase_anon_key: str
    supabase_service_role_key: str
    # Legacy HS256 secret, unused: this project signs ES256 and tokens are verified
    # locally against its cached JWKS (auth/v1/.well-known/jwks.json), with
    # auth.get_user as the fallback. Kept so old env files still parse.
    supabase_jwt_secret: str = ""
    # Run the startup and /health self-check that proves the service key is accepted
    # (app/core/selfcheck.py). Set SUPABASE_SELF_CHECK=false to silence it; tests do, so the
    # suite never talks to a real project.
    supabase_self_check: bool = True

    # ── Google OAuth2 / Calendar API ───────────────────────
    google_client_id: str
    google_client_secret: str

    # ── Encryption ─────────────────────────────────────────
    # 32-byte hex key for AES-256 encryption of Google refresh tokens.
    # Generate with: python -c "import secrets; print(secrets.token_hex(32))"
    encryption_key: str

    # ── TomTom (routing / traffic) ─────────────────────────
    tomtom_api_key: str = ""
    # Routing free tier is 20K requests a month (docs.tomtom.com/pricing); stop at 90% so we never go over.
    tomtom_monthly_limit: int = 18000
    # Set TRAFFIC_ENABLED=false to serve every other endpoint with live traffic switched off.
    traffic_enabled: bool = True

    # ── App ────────────────────────────────────────────────
    allowed_origins: str = "http://localhost:3000"

    # ── Abuse limits ───────────────────────────────────────
    # Sliding-window request limit per minute, per identity, in front of every route.
    # Anonymous callers are keyed by client IP, signed-in ones by user id.
    rate_limit_anon_per_minute: int = 60
    rate_limit_user_per_minute: int = 120
    # TomTom calls one account may spend a day, on top of the global monthly cap, so a
    # single user cannot drain the shared allowance. 150 is roughly four times a heavy
    # real day (a handful of address searches and plan refreshes).
    tomtom_user_daily_limit: int = 150


@lru_cache
def get_settings() -> Settings:
    """Return a cached singleton Settings instance."""
    return Settings()
