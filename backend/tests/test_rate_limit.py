"""Request limiting: anonymous callers are counted per IP, signed-in ones per user id.

The limiter is in memory, so these tests drive the middleware directly through TestClient
with a locally signed token and a JWKS cache patched to its public key.
"""
import base64
import time

import pytest
from cryptography.hazmat.primitives import serialization
from cryptography.hazmat.primitives.asymmetric import rsa
from fastapi import FastAPI
from fastapi.testclient import TestClient
from jose import jwt

from app.core import ratelimit, security
from app.core.config import get_settings

KID = "test-kid"


def _b64(value: int) -> str:
    raw = value.to_bytes((value.bit_length() + 7) // 8, "big")
    return base64.urlsafe_b64encode(raw).rstrip(b"=").decode()


@pytest.fixture(scope="module")
def signing_key():
    key = rsa.generate_private_key(public_exponent=65537, key_size=2048)
    pem = key.private_bytes(
        serialization.Encoding.PEM, serialization.PrivateFormat.PKCS8,
        serialization.NoEncryption(),
    ).decode()
    pub = key.public_key().public_numbers()
    jwk = {"kty": "RSA", "kid": KID, "use": "sig", "alg": "RS256",
           "n": _b64(pub.n), "e": _b64(pub.e)}
    return pem, jwk


def _token(pem: str, sub: str) -> str:
    claims = {"sub": sub, "aud": "authenticated", "exp": int(time.time()) + 600}
    return jwt.encode(claims, pem, algorithm="RS256", headers={"kid": KID})


@pytest.fixture
def client(monkeypatch, signing_key):
    pem, jwk = signing_key
    monkeypatch.setattr(security, "_jwks_cache", {"keys": [jwk], "fetched_at": time.time()})
    monkeypatch.setenv("RATE_LIMIT_ANON_PER_MINUTE", "3")
    monkeypatch.setenv("RATE_LIMIT_USER_PER_MINUTE", "3")
    get_settings.cache_clear()
    ratelimit.reset()
    app = FastAPI()
    app.add_middleware(ratelimit.RateLimitMiddleware)

    @app.get("/thing")
    def thing():
        return {"ok": True}

    @app.get("/health")
    def health():
        return {"status": "ok"}

    yield TestClient(app), pem
    get_settings.cache_clear()
    ratelimit.reset()


def test_anonymous_burst_is_refused_with_retry_after(client):
    http, _ = client
    for _ in range(3):
        assert http.get("/thing").status_code == 200
    refused = http.get("/thing")
    assert refused.status_code == 429
    assert int(refused.headers["Retry-After"]) >= 1
    assert "Too many requests" in refused.json()["detail"]


def test_health_is_never_limited(client):
    http, _ = client
    for _ in range(10):
        assert http.get("/health").status_code == 200


def test_signed_in_users_get_their_own_window(client):
    http, pem = client
    a, b = {"Authorization": "Bearer " + _token(pem, "user-a")}, {"Authorization": "Bearer " + _token(pem, "user-b")}
    for _ in range(3):
        assert http.get("/thing", headers=a).status_code == 200
    assert http.get("/thing", headers=a).status_code == 429
    # another account, same IP, is unaffected
    assert http.get("/thing", headers=b).status_code == 200
    # and so is an anonymous caller from that IP: the user bucket is not the IP bucket
    assert http.get("/thing").status_code == 200


def test_token_that_does_not_verify_falls_back_to_the_ip_bucket(client):
    http, _ = client
    headers = {"Authorization": "Bearer not.a.token"}
    for _ in range(3):
        assert http.get("/thing", headers=headers).status_code == 200
    assert http.get("/thing", headers=headers).status_code == 429


def test_window_slides_after_a_minute():
    ratelimit.reset()
    assert ratelimit.hit("k", 2, now=100.0)[0] is True
    assert ratelimit.hit("k", 2, now=101.0)[0] is True
    allowed, retry_after = ratelimit.hit("k", 2, now=102.0)
    assert allowed is False and retry_after >= 1
    assert ratelimit.hit("k", 2, now=160.1)[0] is True   # first two hits left the window
    ratelimit.reset()


def test_forwarded_client_address_uses_the_last_entry():
    scope = {"headers": [(b"x-forwarded-for", b"203.0.113.9, 198.51.100.7")], "client": ("10.0.0.1", 1234)}
    assert ratelimit.client_ip(scope) == "198.51.100.7"   # what Render's edge saw, not what the caller claimed
    assert ratelimit.client_ip({"headers": [], "client": ("10.0.0.2", 9)}) == "10.0.0.2"
