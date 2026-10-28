-- 005_plan_observations.sql
-- One row per real TomTom leave-plan call: observed travel and delay for an
-- (origin, destination, time) triple. Raw material for judging later whether a
-- learned route-traffic model would beat the tiered refresh schedule on real usage.
-- No extra TomTom calls: rows come from the plan calls the app already makes.
-- Additive only: creates one new table; touches no existing tables, data, or policies.
create table if not exists public.plan_observations (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null,
  event_id uuid,
  origin_kind text not null,              -- 'home' or 'last_location'
  origin_lat double precision,            -- rounded to about 100 m
  origin_lng double precision,
  dest_lat double precision,
  dest_lng double precision,
  event_start timestamptz not null,
  minutes_to_start integer not null,      -- how far ahead of the event the plan was computed
  arrive_by boolean not null,             -- true: historical arrive-by estimate; false: live traffic
  travel_s integer not null,
  free_flow_s integer not null,
  delay_s integer not null,
  observed_at timestamptz not null default now()
);

-- Bucket lookups group by user and the rounded (origin, destination) over time.
create index if not exists plan_observations_user_route_idx
  on public.plan_observations (user_id, origin_lat, origin_lng, dest_lat, dest_lng, observed_at);

alter table public.plan_observations enable row level security;
-- No RLS policies on purpose: only the backend's service role reads/writes this table.
