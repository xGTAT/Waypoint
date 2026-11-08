-- 007_plan_observation_fields.sql
-- Fills the gaps a future typical-traffic model needs in plan_observations:
--   provider      which traffic source answered (today always 'tomtom'; leaves room for a fallback)
--   route_key     the rounded origin->destination pair as one text key, so bucket
--                 queries don't repeat four float comparisons
--   observed_dow  weekday of the observation (ISO: 1=Mon..7=Sun, UTC)
--   observed_hour hour of the observation (0-23, UTC)
-- Live vs historical is already covered by arrive_by (true = arrive-by/historical
-- estimate, false = live traffic). Privacy is already covered: coordinates are
-- rounded to ~100 m and no place names or event titles are stored. Failed
-- provider calls are deliberately not logged: a row means a real traffic answer.
-- Retention: rows are tiny (one per real plan call) and are the model's raw
-- material, so nothing is purged.
-- Additive only: adds columns with defaults/backfill; touches no existing data semantics.

alter table public.plan_observations
  add column if not exists provider text not null default 'tomtom',
  add column if not exists route_key text,
  add column if not exists observed_dow smallint,
  add column if not exists observed_hour smallint;

update public.plan_observations
set route_key = origin_lat::text || ',' || origin_lng::text || '>' || dest_lat::text || ',' || dest_lng::text,
    observed_dow = extract(isodow from observed_at)::smallint,
    observed_hour = extract(hour from observed_at)::smallint
where route_key is null;

create index if not exists plan_observations_route_bucket_idx
  on public.plan_observations (user_id, route_key, observed_dow, observed_hour);
