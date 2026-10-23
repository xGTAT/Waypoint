-- Waypoint migration 001: home, saved places, per-event location and buffer overrides.
-- Additive and idempotent. Run in the Supabase SQL editor (or psql) once.
-- It never drops or rewrites existing data.

-- User profile: home + general arrival buffer
alter table public.users
  add column if not exists home_name text,
  add column if not exists home_address text,
  add column if not exists home_lat double precision,
  add column if not exists home_lng double precision,
  add column if not exists default_buffer_minutes integer not null default 10,
  add column if not exists last_lat double precision,
  add column if not exists last_lng double precision,
  add column if not exists last_location_at timestamptz;

-- Saved places (college, gym, office...), reusable across many events
create table if not exists public.places (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.users(id) on delete cascade,
  name text not null,
  address text,
  lat double precision not null,
  lng double precision not null,
  created_at timestamptz not null default now()
);
create index if not exists places_user_idx on public.places(user_id);
alter table public.places enable row level security;
drop policy if exists "places_owner" on public.places;
create policy "places_owner" on public.places
  for all using (auth.uid() = user_id) with check (auth.uid() = user_id);

-- Events: plain lat/lng (easy to read over REST), assigned place, buffer override
alter table public.calendar_events
  add column if not exists lat double precision,
  add column if not exists lng double precision,
  add column if not exists place_id uuid references public.places(id) on delete set null,
  add column if not exists location_source text,        -- 'calendar' | 'user'
  add column if not exists buffer_override_minutes integer;
create index if not exists calendar_events_user_start_idx
  on public.calendar_events(user_id, start_time);
