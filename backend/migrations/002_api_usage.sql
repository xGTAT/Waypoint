-- Counts TomTom calls per month so the backend can stop before the free quota runs out.
create table if not exists public.api_usage (
  month text primary key,              -- 'YYYY-MM' (UTC)
  tomtom_calls integer not null default 0
);
alter table public.api_usage enable row level security;   -- no policies: service role only
