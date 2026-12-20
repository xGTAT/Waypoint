import pytest
import os

# Dummy settings so tests never need a real .env or touch real services.
for _k in ("SUPABASE_URL", "SUPABASE_ANON_KEY", "SUPABASE_SERVICE_ROLE_KEY", "SUPABASE_JWT_SECRET",
           "GOOGLE_CLIENT_ID", "GOOGLE_CLIENT_SECRET"):
    os.environ.setdefault(_k, "https://test.invalid" if _k == "SUPABASE_URL" else "dummy.dummy.dummy")
os.environ.setdefault("ENCRYPTION_KEY", "00" * 32)
# The startup /health self-check makes a real call to Supabase; tests must never do that.
os.environ.setdefault("SUPABASE_SELF_CHECK", "false")

@pytest.fixture(autouse=True)
def _isolated_idempotency_db(tmp_path, monkeypatch):
    """Tests never touch the real on-disk idempotency record."""
    from app.core import idempotency
    monkeypatch.setattr(idempotency, "_DB_PATH", tmp_path / "idem.sqlite3")
