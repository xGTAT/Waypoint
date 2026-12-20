# Waypoint backend

FastAPI service. It syncs Google Calendar, stores places and buffers in Supabase, and asks TomTom for live traffic to work out when to leave.

## Run it on your computer

1. Install Python 3.10 or newer.
2. In this folder:
   ```
   python -m venv .venv
   .venv/bin/pip install -r requirements.txt      # Windows: .venv\Scripts\pip
   cp .env.example .env
   ```
3. Fill `.env` with your own values: the Supabase keys, the Google client ID and secret, `ENCRYPTION_KEY`, and `TOMTOM_API_KEY` (your TomTom key with the Routing API enabled). Never commit `.env` and never put these keys in the app.
4. Apply `migrations/001_waypoint_features.sql` and `migrations/002_api_usage.sql` in the Supabase SQL editor, in order. Skip any that were already applied.
5. Start it so the phone can reach it:
   ```
   .venv/bin/uvicorn main:app --host 0.0.0.0 --port 8000
   ```
   Check `http://localhost:8000/health`.
6. Phone on the same Wi-Fi. In the app, open Server address and enter `http://<your-computer-LAN-IP>:8000`, then press Test.

## Traffic budget

Every TomTom call is counted in Supabase, atomically, so concurrent requests cannot overshoot and the counts survive restarts. Two caps:

- `TOMTOM_USER_DAILY_LIMIT` (default 150) per account per day, counted by `reserve_tomtom_call_for_user` (migration 011). A plan request over it gets 429 `daily_traffic_limit`; address search silently falls back to the free geocoder.
- `TOMTOM_MONTHLY_LIMIT` (default 18000, under TomTom's free 20,000 per month) for the whole service, the backstop. Over it, plan requests get 503 `traffic_quota`.

If a counter fails, the backend returns 503 and makes no TomTom call. The app then shows traffic as unavailable.

## Request limits

A sliding-window limiter sits in front of every route (in memory, per process): 60 requests a minute per client IP when the request carries no valid token, 120 a minute per user id when it does. Over the limit the API answers 429 with `Retry-After`. `/health` is exempt so Render's own health probe is never refused. The counters reset on a cold start; the per-user TomTom cap above is the durable one.

## Tests

`python -m pytest -q --deselect tests/test_routing_live.py` (the live test needs a real TomTom key).
