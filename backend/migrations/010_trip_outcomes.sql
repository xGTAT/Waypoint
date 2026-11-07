create table if not exists public.trip_outcomes (
 id uuid primary key default gen_random_uuid(),
 user_id uuid not null,
 event_id uuid not null,
 observation_id uuid,
 route_key text,
 travel_mode text not null,
 event_start timestamptz not null,
 planned_leave_at timestamptz not null,
 provider_travel_s integer not null,
 actual_departed_at timestamptz,
 outcome text check(outcome in ('on_time','late_5_10','late_15_plus')),
 departure_dow smallint,
 departure_hour smallint,
 created_at timestamptz not null default now(),
 updated_at timestamptz not null default now(),
 unique(user_id,event_id)
);
alter table public.trip_outcomes enable row level security;
-- Service role only. Every endpoint scopes its reads and writes to authenticated user.
create index if not exists trip_outcomes_bucket_idx on public.trip_outcomes
(user_id,route_key,travel_mode,departure_dow,departure_hour);
