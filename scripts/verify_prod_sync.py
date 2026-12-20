"""verify_prod_sync.py - live prod checks with the real account (no mocks).
Reads D:\Waypoint\backend\.env for Supabase keys; prints machine-readable lines only, never secrets."""
import base64, hashlib, hmac, json, os, sys, time, urllib.request

env = {}
for line in open(r"D:\Waypoint\backend\.env", encoding="utf-8"):
    line = line.strip()
    if line and not line.startswith("#") and "=" in line:
        k, v = line.split("=", 1)
        env[k.strip()] = v.strip()

TEST_EMAIL = os.environ.get("WAYPOINT_TEST_EMAIL", "").strip()
if not TEST_EMAIL:
    print("Set WAYPOINT_TEST_EMAIL to the account email this script should check.")
    sys.exit(2)

URL = env["SUPABASE_URL"].rstrip("/")
SRK = env["SUPABASE_SERVICE_ROLE_KEY"]
JWT_SECRET = env["SUPABASE_JWT_SECRET"].encode()
PROD = "https://waypoint-taupe-two.vercel.app"

def req(url, headers, method="GET", body=None):
    r = urllib.request.Request(url, method=method, data=body)
    for k, v in headers.items():
        r.add_header(k, v)
    try:
        with urllib.request.urlopen(r, timeout=60) as resp:
            return resp.status, resp.read().decode()
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode()
    except Exception as e:
        return 0, str(e)

st, body = req(URL + "/auth/v1/admin/users?page=1&per_page=100",
               {"apikey": SRK, "Authorization": "Bearer " + SRK})
uid = None
try:
    for u in json.loads(body).get("users", []):
        if u.get("email") == TEST_EMAIL:
            uid = u["id"]
except Exception:
    pass
print("USER_STATUS", st, "UID", uid or "none")
if not uid:
    sys.exit(1)

def b64(b):
    return base64.urlsafe_b64encode(b).rstrip(b"=").decode()

now = int(time.time())
hdr = b64(json.dumps({"alg": "HS256", "typ": "JWT"}).encode())
pay = b64(json.dumps({"sub": uid, "aud": "authenticated", "role": "authenticated",
                      "email": TEST_EMAIL, "iat": now, "exp": now + 900}).encode())
sig = b64(hmac.new(JWT_SECRET, (hdr + "." + pay).encode(), hashlib.sha256).digest())
tok = hdr + "." + pay + "." + sig
H = {"Authorization": "Bearer " + tok, "Content-Type": "application/json"}

st, body = req(PROD + "/health", {})
print("HEALTH_STATUS", st)

st, body = req(PROD + "/calendar/sync", H, method="POST", body=b"{}")
count = -1
try:
    count = json.loads(body).get("events_synced", -1)
except Exception:
    pass
print("SYNC_STATUS", st, "SYNC_COUNT", count)

st, body = req(PROD + "/calendar/events", H)
next_min = -1
located = 0
first_id = ""
try:
    events = json.loads(body)
    now_ms = time.time() * 1000
    from datetime import datetime
    ups = []
    for e in events:
        try:
            stms = datetime.fromisoformat(e["start_time"].replace("Z", "+00:00")).timestamp() * 1000
        except Exception:
            continue
        if stms > now_ms:
            ups.append((stms, e))
    ups.sort(key=lambda x: x[0])
    if ups:
        stms, e = ups[0]
        next_min = round((stms - now_ms) / 60000)
        located = 1 if (e.get("lat") is not None and e.get("lng") is not None) else 0
        first_id = e.get("id") or ""
except Exception:
    pass
print("EVENTS_STATUS", st, "NEXT_START_MIN", next_min, "NEXT_LOCATED", located)

if first_id and located:
    st, body = req(PROD + "/dispatch/plan/" + first_id + "?origin=home&polyline=false", H)
    print("PLAN_STATUS", st)
else:
    print("PLAN_STATUS", "skipped-no-located-event")
