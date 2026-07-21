"""
app/core/database.py — Supabase client singletons.

Two clients:
  - supabase_client (anon key): Respects RLS. For user-scoped requests.
  - service_client  (service key): Bypasses RLS. For backend-only operations.
"""

from functools import lru_cache
from supabase import Client, create_client
from app.core.config import get_settings


@lru_cache
def get_supabase_client() -> Client:
    """Anon-key client — respects Row Level Security."""
    settings = get_settings()
    return create_client(settings.supabase_url, settings.supabase_anon_key)


@lru_cache
def get_service_client() -> Client:
    """Service-role client — bypasses RLS. Use ONLY for trusted backend jobs."""
    settings = get_settings()
    return create_client(settings.supabase_url, settings.supabase_service_role_key)
