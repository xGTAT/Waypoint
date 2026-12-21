<!-- readme-gen:hero:start -->
<div align="center">

<img src="https://capsule-render.vercel.app/api?type=waving&color=0:1B1A3A,100:E8552D&height=200&section=header&text=Waypoint&fontSize=70&fontColor=ffffff&desc=Know%20exactly%20when%20to%20leave&descAlignY=60&descSize=18" alt="Waypoint" />

<!-- readme-gen:badges:start -->
[![Android CI](https://img.shields.io/github/actions/workflow/status/xGTAT/Waypoint/android.yml?branch=main&style=flat&logo=githubactions&logoColor=white&label=android)](https://github.com/xGTAT/Waypoint/actions/workflows/android.yml)
[![Backend CI](https://img.shields.io/github/actions/workflow/status/xGTAT/Waypoint/backend.yml?branch=main&style=flat&logo=githubactions&logoColor=white&label=backend)](https://github.com/xGTAT/Waypoint/actions/workflows/backend.yml)
[![Emulator smoke](https://img.shields.io/github/actions/workflow/status/xGTAT/Waypoint/emulator-smoke.yml?branch=main&style=flat&logo=githubactions&logoColor=white&label=emulator)](https://github.com/xGTAT/Waypoint/actions/workflows/emulator-smoke.yml)
[![Last commit](https://img.shields.io/github/last-commit/xGTAT/Waypoint?style=flat&logo=git&logoColor=white)](https://github.com/xGTAT/Waypoint/commits/main)

[![Kotlin](https://skillicons.dev/icons?i=kotlin,python,fastapi,supabase,githubactions,gradle,androidstudio,postgres)](https://skillicons.dev)
<!-- readme-gen:badges:end -->

</div>
<!-- readme-gen:hero:end -->

> Your calendar tells you when something starts. Nothing tells you when to leave, and the drive you planned for is rarely the drive you get.
>
> **Waypoint** reads your Google Calendar, works out the route from where you are right now, adds the buffer you like, and sends two notifications: one to get ready, one at the moment you should walk out.

<img src="https://capsule-render.vercel.app/api?type=rect&color=0:1B1A3A,100:E8552D&height=3&section=header" alt="" />

<!-- readme-gen:screenshots:start -->
## Screenshots

<div align="center">

| Today | Week | Places |
|:---:|:---:|:---:|
| <img src="screenshots/today-light.png" width="240" alt="Today: map with the route, the leave-at pill and the day's events" /> | <img src="screenshots/week.png" width="240" alt="Week: the next fourteen days" /> | <img src="screenshots/places.png" width="240" alt="Places: saved places, the arrival buffer, notifications" /> |
| The leave time, the route it came from, the day ahead | Fourteen days, one at a time | Saved places and the buffer used everywhere |

| Today, dark | Week, dark |
|:---:|:---:|
| <img src="screenshots/today-dark.png" width="240" alt="Today in dark mode: one flat black surface" /> | <img src="screenshots/week-dark.png" width="240" alt="Week in dark mode" /> |
| One flat surface, the same colour as the bar under it | The same, a fortnight at a time |

</div>

Captured from a debug build on an Android emulator (Pixel 6, API 34). The events and places on screen are the app's own debug fixture, not a real calendar.
<!-- readme-gen:screenshots:end -->

## What it does

| | |
|:--|:--|
| **⏰ The leave time, not the start time**<br>Every event gets a leave time built from the actual drive, the traffic on it, and how early you want to arrive. | **🚦 Live traffic on the route**<br>One TomTom call per plan, made for the moment you would leave. Travel time, free-flow time and the delay come back together. |
| **🧭 Places once, reused forever**<br>Save a college, an office, a station. Assign it to one event, to a whole day, or to every event with a matching title. | **🛣️ An alternative when it matters**<br>If traffic adds 3 minutes or more and 25% over free-flow, and another route saves 3 minutes, Waypoint offers it with a Maps link that starts on that route. |
| **🔔 Two alerts, not one**<br>A get-ready notification 10 minutes before you leave, then the leave alert itself. A recheck alarm refreshes the plan just before it fires. | **🚇 Car, walking and metro**<br>The API also accepts bicycle, but the app does not offer it yet. The metro estimate is scheduled from a bundled Pune station dataset, not live. |
| **📊 A buffer you set**<br>Per event, per category, or one default for everything. Ten minutes when nothing is set. | **🔁 It learns a little**<br>After a trip it asks how it went. Answers on the same route can widen the planning allowance, never narrow it, capped at 10 minutes. |

## How it works

1. **Sign in.** Google sign-in runs through Credential Manager. Supabase creates the session from the Google ID token and the app receives a one-time server auth code. It posts that code to the backend, which exchanges it for a calendar refresh token and stores it encrypted with AES-256. The phone never holds the refresh token, and the TomTom key never leaves the server.
2. **Sync.** `POST /calendar/sync` reads the calendar through the Google Calendar API and writes the events into Postgres. Sync is one-way: the app can delete an event from its own copy and leaves a tombstone so the next sync does not bring it back, but Google Calendar itself is never modified.
3. **Place and buffer.** Every event gets a destination (a saved place or a one-off pin) and a category. Leave time is `event start - travel time - buffer`, and the buffer resolves in order: event override, then category, then your default.
4. **Plan.** `GET /dispatch/plan/{id}` picks the origin (your latest phone location if it is under 15 minutes old, otherwise your saved home), calls TomTom with a departure time, and returns distance, travel time, free-flow time, the traffic delay, an alternative when one is worth it, and a Maps link.
5. **Alerts.** The app stores the leave time and arms the get-ready alarm, a recheck alarm and the leave alarm. A background worker refreshes the plan on a cadence that loosens with distance: hourly more than 3 hours out, every 30 minutes between 1 and 3 hours, every 15 minutes inside the last hour.
6. **Feedback.** `POST /dispatch/trip-start` and `POST /dispatch/trip-outcome` record the real departure and how the trip went, next to the plan that produced it.

<img src="https://capsule-render.vercel.app/api?type=rect&color=0:1B1A3A,100:E8552D&height=3&section=header" alt="" />

## Quick start

```bash
git clone https://github.com/xGTAT/Waypoint.git
cd Waypoint/backend
python -m venv .venv
.venv/bin/pip install -r requirements.txt
cp .env.example .env          # Supabase keys, Google client, ENCRYPTION_KEY, TOMTOM_API_KEY
.venv/bin/uvicorn main:app --host 0.0.0.0 --port 8000
```

Apply `backend/migrations/001` through `011` in the Supabase SQL editor first, in order. `GET /health` answers `{"status":"ok"}` when the service is up.

The Android app is a separate step:

```bash
cd ../app
sh ./gradlew :app:assembleDebug     # JDK 17, Android Studio or the command line
```

A debug build talks to `http://10.0.2.2:8000`, which is the emulator's route to your machine. Point it elsewhere with `-PwaypointDebugUrl=https://...`. The Supabase URL, Supabase publishable key and Google web client ID are `BuildConfig` fields in `app/app/build.gradle.kts`; replace them with your own before building.

A release build refuses to compile without `-PwaypointReleaseUrl=https://...` and an `app/keystore.properties` file. That is deliberate: a release should fail rather than ship pointing at a laptop.

## Architecture

```mermaid
graph LR
  A["📱 Waypoint Android<br/>Kotlin · Compose"] -->|"bearer token"| B["🔀 FastAPI backend<br/>Render"]
  A -.->|"sign-in"| C["🔐 Supabase Auth"]
  B -->|"service role"| D[("🗄️ Supabase Postgres")]
  B -->|"calendar.readonly"| E["🌐 Google Calendar API"]
  B -->|"calculateRoute"| F["🌐 TomTom Routing API"]
  B -->|"geocode + cache"| G["🌐 OpenStreetMap Nominatim"]
  A -->|"map tiles"| H["🌐 MapLibre / OSM"]
```

The app is a thin client: it renders, holds the alarms and keeps a small cache. Every decision that needs the network, a secret or a database row happens in the backend.

<!-- readme-gen:tree:start -->
## Project structure

```
📦 Waypoint
├── 📂 app/                    # Android app: Kotlin, Compose, Hilt
│   ├── 📂 src/main/java/com/waypoint/app/
│   │   ├── 📂 ui/            # screens (home, schedule, places, settings), design system
│   │   ├── 📂 alerts/        # alarm policy, notifier, refresh worker
│   │   ├── 📂 data/          # Retrofit API, repositories, models
│   │   └── 📂 share/         # shared text to event parser
│   └── 📂 src/test/          # JVM unit tests, Roborazzi renders
├── 📂 backend/               # FastAPI service
│   ├── 📂 app/api/           # auth, calendar, preferences, places, dispatch routers
│   ├── 📂 app/services/      # routing, dispatch maths, transit, calendar sync, usage caps
│   ├── 📂 migrations/        # 001 to 011, applied in order in Supabase
│   └── 📂 tests/             # pytest suite, live provider test deselected
├── 📂 docs/                  # workflow, build notes, observation template
├── 📂 scripts/               # local build/test batch scripts, CI helpers
└── 📂 frontend/              # early React + Vite prototype, not part of the app or its CI
```
<!-- readme-gen:tree:end -->

## Stack

| Area | What it uses |
| --- | --- |
| App | Kotlin 2.1.0, Jetpack Compose (BOM 2024.12.01), Material 3, Hilt 2.53.1, Navigation Compose 2.8.5, Retrofit 2.11.0 with Moshi 1.15.1, OkHttp 4.12.0, Supabase-kt 3.1.1, MapLibre 11.5.2, WorkManager 2.9.1, Coil 2.7.0 |
| App build | Android Gradle Plugin 8.7.3, JDK 17, `minSdk` 26, `targetSdk` 35, version 0.1.0 |
| Backend | Python 3.12, FastAPI 0.111.0, uvicorn 0.30.0, Pydantic 2.7, supabase-py 2.16.0, httpx 0.27.0, google-api-python-client 2.130.0, cryptography 51.0.1 |
| Data | Supabase Postgres: users and profiles, saved places, calendar events, categories, TomTom usage counters, geocode cache, plan observations, trip outcomes |
| Auth | Supabase Auth with Google, plus Google OAuth for calendar access |
| Traffic | TomTom Routing API v1 (`calculateRoute`) |
| Geocoding | OpenStreetMap Nominatim, cached in the database |
| Hosting | Render for the API, GitHub Actions for builds |

## Configuration

| Variable | What it is |
| --- | --- |
| `SUPABASE_URL` | Supabase project URL |
| `SUPABASE_ANON_KEY` | Supabase anon key |
| `SUPABASE_SERVICE_ROLE_KEY` | Service key, server side only |
| `SUPABASE_SELF_CHECK` | Set to `false` to skip the startup database self-check |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | Google OAuth client used for the calendar token exchange |
| `ENCRYPTION_KEY` | 32-byte hex key for AES-256 encryption of stored Google refresh tokens |
| `ALLOWED_ORIGINS` | Comma-separated CORS origins |
| `TOMTOM_API_KEY` | TomTom Routing API key |
| `TOMTOM_MONTHLY_LIMIT` | Service-wide monthly cap, default 18000 (under the free 20000) |
| `TOMTOM_USER_DAILY_LIMIT` | Per-account daily cap, default 150 |
| `TRAFFIC_ENABLED` | Set to `false` to serve every route with live traffic switched off |

Every TomTom call is counted in Postgres before it is made, so concurrent requests cannot overshoot. Over a cap the plan endpoint answers 429 or 503 and the app reports traffic as unavailable. A sliding-window limiter sits in front of every route: 60 requests a minute per client IP without a token, 120 a minute per user id with one.

## Tests and CI

| Workflow | Runs when | What it does |
| --- | --- | --- |
| `android.yml` | Push touching `app/**`, a `v*` tag, or by hand | Unit tests and lint on every run; a signed release APK only for a tag or a manual dispatch |
| `backend.yml` | Push or pull request touching `backend/**` | The pytest suite, with the live TomTom test deselected |
| `emulator-smoke.yml` | Push touching `app/**`, or by hand | Boots an emulator, launches the app, taps each tab, checks the back gesture, publishes screenshots |
| `ui-previews.yml` | Push to the `ui-previews` branch, or by hand | Renders the Compose screens on the JVM with Roborazzi and publishes the PNGs |

The emulator run cannot sign in to Google, so it covers the tabs and the layouts with a debug-only skip-login flag. Calendar sync, plans and alerts stay covered by unit tests and the server logs.

Backend tests run with `python -m pytest -q --deselect tests/test_routing_live.py` from `backend/`; the deselected test makes a real TomTom call and needs a real key.

## Build and release

The release APK is built by `android.yml` from four repository secrets: `RELEASE_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS` and `RELEASE_KEY_PASSWORD`. The backend URL ships inside the APK and defaults to the deployed Render service; override it with a repository variable named `WAYPOINT_RELEASE_URL`.

Each release run force-pushes the single APK to an orphan `ci-apk` branch so the file can be downloaded without a token. The emulator screenshots go to `ci-shots` the same way. `main` is never touched by either.

The API runs on Render at `https://waypoint-api-bphc.onrender.com`; `backend/Procfile` is its start command. How Render deploys is configured in the Render dashboard, not in this repository.

## Status

Working today, covered by tests and CI:

- Google sign-in, calendar sync, and the reconnect path when Google refuses a sync.
- The Today, Week and Places tabs, with the map, the leave-at pill and the event sheet.
- Saved places, address search, bulk place assignment by title, per-event category and buffer overrides.
- Leave plans with buffer resolution, the get-ready and leave alerts, and the background refresh.
- Live traffic: the backend calls TomTom's Routing API for the route at the planned departure time and returns travel time, the traffic delay, an alternative when one is worth it, and a Maps link.
- Trip feedback and its effect on the planning allowance.

Still open:

- **Metro** covers Pune only, with scheduled estimates and no live delays or walking directions.
- **Learning** from feedback widens a planning allowance on the same route. It is not a trained traffic model.
- **Not built:** sharing a schedule out to other people, an iOS app, a Play Store release.
- `docs/build-notes/` keeps the emulator pass notes, the bug log and the open UI list.

## Privacy

The app holds a read-only grant on Google Calendar and cannot write to it. It keeps your latest location fix and replaces it on each update. Each plan is logged with the origin rounded to about 100 metres, so routes can be compared later. Saved places and category settings can be deleted from Settings in one step; events keep their rows and fall back to the default buffer.

<!-- readme-gen:health:start -->
## Project health

| Category | Status | Score |
|:---------|:------:|------:|
| Tests | ████████████████████ | 100% |
| CI/CD | ████████████████░░░░ | 80% |
| Type safety | ████████████░░░░░░░░ | 60% |
| Documentation | ████████████████░░░░ | 80% |
| Coverage | ████░░░░░░░░░░░░░░░░ | 20% |

> **Overall: 68%**. Solid where it counts, thin on coverage reporting.
<!-- readme-gen:health:end -->

<div align="center">

<img src="https://capsule-render.vercel.app/api?type=waving&color=0:E8552D,100:1B1A3A&height=120&section=footer" alt="" />

Built by [Shravan Tiwari](https://github.com/xGTAT) · waypointgotime@gmail.com

</div>
