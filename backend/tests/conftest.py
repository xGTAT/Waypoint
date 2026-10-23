import os

# Dummy settings so tests never need a real .env or touch real services.
for _k in ("SUPABASE_URL", "SUPABASE_ANON_KEY", "SUPABASE_SERVICE_ROLE_KEY", "SUPABASE_JWT_SECRET",
           "GOOGLE_CLIENT_ID", "GOOGLE_CLIENT_SECRET"):
    os.environ.setdefault(_k, "https://test.invalid" if _k == "SUPABASE_URL" else "dummy.dummy.dummy")
os.environ.setdefault("ENCRYPTION_KEY", "00" * 32)
