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
    # Not used: tokens are verified by Supabase (auth.get_user), so the legacy JWT secret is optional.
    supabase_jwt_secret: str = ""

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


@lru_cache
def get_settings() -> Settings:
    """Return a cached singleton Settings instance."""
    return Settings()
