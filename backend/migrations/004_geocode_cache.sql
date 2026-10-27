-- 004_geocode_cache.sql
-- Shared geocode cache: one row per normalized address, shared across users, so a
-- once-resolved address never costs another Nominatim lookup for any user or sync.
-- Additive only: creates one new table; touches no existing tables, data, or policies.
create table if not exists public.geocode_cache (
  normalized_address text primary key,          -- lower-cased, whitespace-collapsed address
  address text not null,                        -- original address as first seen
  lat double precision,
  lng double precision,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

alter table public.geocode_cache enable row level security;
-- No RLS policies on purpose: only the backend's service role reads/writes this table.
