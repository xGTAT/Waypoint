# 📍 Location-Aware Smart Dispatcher — Implementation Plan

> A proactive scheduling and routing app that tells users exactly when they need to leave for their next destination.

---

## Table of Contents
1. [System Architecture](#1-system-architecture)
2. [Tech Stack](#2-tech-stack)
3. [Database Schema](#3-database-schema)
4. [Core Logic Design](#4-core-logic-design)
5. [Phase-by-Phase Roadmap](#5-phase-by-phase-roadmap)
6. [API Design](#6-api-design)
7. [Mobile Client Architecture](#7-mobile-client-architecture)
8. [Backend Architecture](#8-backend-architecture)
9. [Security & Privacy](#9-security--privacy)
10. [Testing Strategy](#10-testing-strategy)

---

## 1. System Architecture

```mermaid
graph TB
    subgraph Mobile["📱 Mobile Client (Android)"]
        UI[Jetpack Compose UI]
        GM[Geofence Manager]
        NS[Notification Service]
        CS[Calendar Sync]
    end

    subgraph Backend["☁️ Backend (FastAPI)"]
        API[REST API Layer]
        WS[WebSocket Gateway]
        CQ[Cron Queue - APScheduler]
        ND[Notification Dispatcher]
        RL[Route Logic Engine]
        GEO[Geospatial Engine - PostGIS]
    end

    subgraph External["🌐 External Services"]
        GC[Google Calendar API]
        GM2[Google Maps Distance Matrix]
        FCM[Firebase Cloud Messaging]
        MAPS[Mapbox / HERE Maps]
    end

    subgraph DB["🗄️ Database (Supabase + PostgreSQL)"]
        USERS[(Users & Prefs)]
        EVENTS[(Calendar Events)]
        BLOCKS[(Event Blocks)]
        NOTIFS[(Notification Log)]
    end

    UI --> API
    CS --> GC
    CS --> API
    GM --> API
    API --> GEO
    API --> RL
    CQ --> RL
    RL --> GM2
    RL --> ND
    ND --> FCM
    FCM --> NS
    API --> DB
    GEO --> DB
```

---

## 2. Tech Stack

| Layer | Technology | Rationale |
|---|---|---|
| **Mobile** | Android (Kotlin + Jetpack Compose) | Native geofencing APIs, smooth map rendering |
| **Maps (Mobile)** | Google Maps SDK / Mapbox SDK | Rich interactive map + traffic overlay |
| **Backend** | FastAPI (Python 3.11+) | Async-native, fast, great for event-driven jobs |
| **Task Queue** | APScheduler + Redis | Lightweight cron for departure time scheduling |
| **Database** | Supabase (PostgreSQL + PostGIS) | Geospatial queries, real-time subscriptions, auth |
| **Push Notifications** | Firebase Cloud Messaging (FCM) | Reliable background delivery on Android |
| **Calendar Integration** | Google Calendar API (OAuth2) | Read-only event sync |
| **Distance Matrix** | Google Maps Distance Matrix API | Real-time transit + traffic data |
| **Auth** | Supabase Auth (Google OAuth2) | Seamless Google SSO → Calendar permissions |
| **Deployment** | Railway / Render (backend) + Play Store (mobile) | Simple CI/CD pipelines |

---

## 3. Database Schema

### `users`
```sql
CREATE TABLE users (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email           TEXT UNIQUE NOT NULL,
    display_name    TEXT,
    home_lat        DOUBLE PRECISION,
    home_lng        DOUBLE PRECISION,
    google_cal_token TEXT,           -- encrypted refresh token
    created_at      TIMESTAMPTZ DEFAULT now()
);
```

### `event_categories`
```sql
CREATE TABLE event_categories (
    id              SERIAL PRIMARY KEY,
    user_id         UUID REFERENCES users(id) ON DELETE CASCADE,
    name            TEXT NOT NULL,          -- e.g. "Lecture", "Date", "Interview"
    buffer_minutes  INTEGER NOT NULL DEFAULT 10,
    is_default      BOOLEAN DEFAULT false
);
```

### `calendar_events`
```sql
CREATE TABLE calendar_events (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID REFERENCES users(id) ON DELETE CASCADE,
    gcal_event_id   TEXT,
    title           TEXT,
    start_time      TIMESTAMPTZ NOT NULL,
    end_time        TIMESTAMPTZ NOT NULL,
    location_name   TEXT,
    location        GEOGRAPHY(POINT, 4326),  -- PostGIS spatial type
    category_id     INTEGER REFERENCES event_categories(id),
    block_id        UUID,                    -- groups back-to-back same-location events
    notif_scheduled BOOLEAN DEFAULT false,
    notif_sent      BOOLEAN DEFAULT false
);
```

### `event_blocks`
```sql
CREATE TABLE event_blocks (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID REFERENCES users(id),
    location        GEOGRAPHY(POINT, 4326),
    block_start     TIMESTAMPTZ,
    block_end       TIMESTAMPTZ,             -- end of last event in the block
    next_event_id   UUID REFERENCES calendar_events(id)
);
```

### `notification_log`
```sql
CREATE TABLE notification_log (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID REFERENCES users(id),
    event_id        UUID REFERENCES calendar_events(id),
    scheduled_at    TIMESTAMPTZ,
    sent_at         TIMESTAMPTZ,
    suppressed      BOOLEAN DEFAULT false,   -- geofence suppression
    suppression_reason TEXT
);
```

---

## 4. Core Logic Design

### 4.1 The Dispatch Formula

```
Departure Time = Event Start Time
               − Real-Time Transit Duration
               − Category Buffer Minutes
               − Safety Margin (2 min)
```

### 4.2 Event Block Detection Algorithm

```python
def build_event_blocks(events: list[Event]) -> list[Block]:
    """
    Group consecutive events at the same location into blocks.
    Two events are in the same block if:
    - They share the same location (within 100m radius)
    - The gap between them is < 30 minutes
    """
    blocks = []
    current_block = [events[0]]

    for i in range(1, len(events)):
        prev = events[i - 1]
        curr = events[i]

        same_location = haversine(prev.location, curr.location) < 100  # meters
        gap_minutes = (curr.start_time - prev.end_time).seconds / 60

        if same_location and gap_minutes < 30:
            current_block.append(curr)
        else:
            blocks.append(Block(events=current_block))
            current_block = [curr]

    blocks.append(Block(events=current_block))
    return blocks
```

### 4.3 Geofence Suppression Logic

```python
async def should_suppress_notification(user_id: str, event: Event) -> bool:
    """
    Suppress the notification if the user is already
    within 200m of the event location.
    """
    user_location = await get_last_known_location(user_id)
    distance = haversine(user_location, event.location)
    return distance < 200  # meters
```

### 4.4 Notification Scheduling Flow

```mermaid
flowchart TD
    A[Sync Google Calendar Events] --> B[Geocode event locations]
    B --> C[Run Block Detection Algorithm]
    C --> D{Is next event in\na new location?}
    D -- No --> E[Wait for block end time]
    D -- Yes --> F[Fetch real-time transit time\nfrom Distance Matrix API]
    E --> F
    F --> G[Calculate exact departure time]
    G --> H[Schedule APScheduler job\nat departure time]
    H --> I{At departure time:\nCheck geofence}
    I -- User already there --> J[Suppress & log]
    I -- User NOT there --> K[Send FCM Push Notification]
    K --> L[Log notification sent]
```

---

## 5. Phase-by-Phase Roadmap

### Phase 1 — Foundation (Weeks 1–3)

> [!IMPORTANT]
> This phase establishes the database, auth, and basic API — everything else builds on it.

**Backend**
- [ ] Initialize FastAPI project with folder structure
- [ ] Set up Supabase project + enable PostGIS extension
- [ ] Implement Supabase Auth with Google OAuth2
- [ ] Create all database tables and RLS policies
- [ ] Implement CRUD endpoints for users and event categories
- [ ] Write Google Calendar sync service (OAuth2 token refresh + event pull)

**Mobile**
- [ ] Initialize Android project (Kotlin + Jetpack Compose)
- [ ] Implement Google Sign-In flow
- [ ] Request Calendar + Location permissions
- [ ] Basic home screen displaying today's events (fetched from backend)

---

### Phase 2 — Core Engine (Weeks 4–6)

> [!IMPORTANT]
> This is the intellectual core of the app — the block detection, dispatch formula, and notification scheduling.

**Backend**
- [ ] Implement event block detection algorithm
- [ ] Integrate Google Maps Distance Matrix API
- [ ] Build `RouteLogicEngine` — calculates departure times
- [ ] Set up APScheduler with Redis for job persistence
- [ ] Implement FCM notification sending with payload schema
- [ ] Build `/sync` endpoint that re-runs block detection + reschedules jobs on calendar change

**Mobile**
- [ ] Implement `GeofenceManager` using Android Geofencing API
- [ ] On geofence triggers, call backend `/user/location` to update presence
- [ ] Display event timeline on home screen with countdown to departure

---

### Phase 3 — Calendar Integration & Preferences (Weeks 7–9)

**Backend**
- [ ] Google Calendar webhook (push notifications) to auto-sync on event changes
- [ ] Category inference engine — auto-tag events based on title keywords
- [ ] Implement geofence suppression check before every notification send

**Mobile**
- [ ] Category & buffer preference screen (per-category buffer editor)
- [ ] Manual event creation / override screen
- [ ] Map screen: show current location, next event location, and route preview
- [ ] Notification tap → deep link to event detail screen

---

### Phase 4 — Polish & Intelligence (Weeks 10–12)

**Backend**
- [ ] Historical data analysis — did user actually leave on time? Learn from it.
- [ ] Multi-modal transit support (walking, driving, transit — user preference)
- [ ] Batch notification reschedule on daily cron (midnight refresh)

**Mobile**
- [ ] Animated "Leave in X minutes" widget on home screen
- [ ] Widget for Android home screen (Glance API)
- [ ] Dark mode + theming
- [ ] Onboarding flow for new users

---

### Phase 5 — Hardening & Launch (Weeks 13–15)

- [ ] Battery impact testing (Doze mode, background restrictions)
- [ ] End-to-end integration tests
- [ ] Privacy policy + data deletion flow (GDPR)
- [ ] Play Store listing + internal testing track
- [ ] Backend load testing with Locust

---

## 6. API Design

### Authentication
```
POST   /auth/google          → Exchange Google auth code for session token
POST   /auth/refresh         → Refresh access token
DELETE /auth/logout          → Revoke session
```

### Calendar
```
POST   /calendar/sync        → Trigger manual calendar sync
GET    /calendar/events      → List today's events with block groupings
GET    /calendar/events/{id} → Single event detail
```

### Preferences
```
GET    /preferences/categories         → List all event categories + buffers
POST   /preferences/categories         → Create new category
PATCH  /preferences/categories/{id}    → Update buffer minutes
DELETE /preferences/categories/{id}    → Delete category
```

### Routing & Dispatch
```
POST   /dispatch/calculate   → Manually trigger route calculation for an event
GET    /dispatch/status      → Get all scheduled notifications for today
```

### Location (from Mobile)
```
POST   /user/location        → Update user's last known GPS coordinates
```

---

## 7. Mobile Client Architecture

```
app/
├── ui/
│   ├── home/          → HomeScreen, EventCard, DepartureCountdown
│   ├── map/           → MapScreen, RouteOverlay
│   ├── preferences/   → CategoryEditor, BufferSlider
│   ├── onboarding/    → OnboardingFlow, PermissionsScreen
│   └── theme/         → Color, Typography, Shape tokens
├── data/
│   ├── api/           → Retrofit interfaces + DTOs
│   ├── repository/    → EventRepository, UserRepository
│   └── local/         → Room DB for offline caching
├── service/
│   ├── GeofenceService.kt   → Background geofence listener
│   └── CalendarSyncWorker.kt → WorkManager periodic sync
└── di/                → Hilt dependency injection modules
```

### Key Android Permissions Required
```xml
<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />
<uses-permission android:name="android.permission.ACCESS_BACKGROUND_LOCATION" />
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
<uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />
```

---

## 8. Backend Architecture

```
backend/
├── app/
│   ├── api/
│   │   ├── auth.py          → OAuth2 endpoints
│   │   ├── calendar.py      → Sync + event endpoints
│   │   ├── preferences.py   → Category CRUD
│   │   ├── dispatch.py      → Manual dispatch trigger
│   │   └── location.py      → User location update
│   ├── core/
│   │   ├── config.py        → Settings from .env
│   │   ├── database.py      → Async SQLAlchemy + Supabase client
│   │   └── security.py      → JWT validation, token encryption
│   ├── services/
│   │   ├── calendar_sync.py     → Google Calendar API integration
│   │   ├── block_detector.py    → Event block grouping algorithm
│   │   ├── route_engine.py      → Distance Matrix + departure calculation
│   │   ├── scheduler.py         → APScheduler job management
│   │   ├── notifier.py          → FCM push dispatch
│   │   └── geofence_checker.py  → Suppression logic
│   └── models/
│       ├── user.py
│       ├── event.py
│       └── notification.py
├── tests/
│   ├── unit/
│   └── integration/
├── alembic/             → Database migrations
├── pyproject.toml
└── Dockerfile
```

---

## 9. Security & Privacy

| Concern | Mitigation |
|---|---|
| Google OAuth tokens | Encrypted at rest in DB using AES-256; never exposed in API responses |
| Location data | Only last known location stored; auto-purged after 24 hours |
| Calendar data | Read-only scope; never stored raw, only geocoded events |
| API authentication | JWT tokens with 1-hour expiry + refresh rotation |
| Database access | Supabase Row-Level Security (RLS) — users only access their own data |
| GDPR compliance | `/user/delete` endpoint hard-deletes all data including notification logs |

---

## 10. Testing Strategy

### Unit Tests
- Block detection algorithm (edge cases: single event, all same location, all different)
- Dispatch formula calculation
- Geofence suppression radius check
- Category buffer lookup

### Integration Tests
- Google Calendar sync → block detection → departure time calculation → notification schedule
- Location update → suppression check → notification cancel

### End-to-End Tests
- Full user journey: Sign in → Grant calendar access → View events → Receive departure notification
- Geofence suppression: Simulate user at event location → verify notification is not sent

### Load Testing (Locust)
- Simulate 500 concurrent users with events starting within the next 60 minutes
- Validate APScheduler handles burst of 500 simultaneous job executions

---

## Immediate Next Steps

> [!NOTE]
> The highest-leverage starting point is Phase 1. Getting auth and calendar sync working first unlocks everything else.

1. **Set up Supabase project** — create DB, enable PostGIS, configure Google OAuth provider
2. **Initialize FastAPI project** — install `fastapi`, `sqlalchemy[asyncio]`, `apscheduler`, `redis`, `google-auth`
3. **Initialize Android project** — Jetpack Compose, Hilt, Retrofit, Google Maps SDK
4. **Obtain API keys** — Google Calendar API, Google Maps Distance Matrix API, Firebase project for FCM
5. **Build the sync pipeline first** — the rest of the logic depends on reliable event data flowing in
