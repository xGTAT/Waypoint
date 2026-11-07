-- Additive schema only. Apply with owner authority, never via app startup.
alter table public.users add column if not exists default_travel_mode text not null default 'car'
  check (default_travel_mode in ('car','bicycle','pedestrian','metro'));
alter table public.calendar_events add column if not exists travel_mode text
  check (travel_mode in ('car','bicycle','pedestrian','metro'));
alter table public.plan_observations
  add column if not exists travel_mode text not null default 'car',
  add column if not exists requested_depart_at timestamptz,
  add column if not exists planned_leave_at timestamptz,
  add column if not exists travel_high_s integer;
