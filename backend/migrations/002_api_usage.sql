-- Monthly TomTom call budget. One atomic statement, so concurrent requests cannot
-- overshoot the limit and the count survives backend restarts.
create table if not exists public.api_usage (
  month text primary key,              -- 'YYYY-MM' (UTC)
  tomtom_calls integer not null default 0
);
alter table public.api_usage enable row level security;   -- no policies: service role only

create or replace function public.reserve_tomtom_call(p_month text, p_limit integer)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
declare n integer;
begin
  insert into public.api_usage(month, tomtom_calls) values (p_month, 1)
  on conflict (month) do update set tomtom_calls = public.api_usage.tomtom_calls + 1
    where public.api_usage.tomtom_calls < p_limit
  returning tomtom_calls into n;
  return n is not null;       -- null: limit reached, nothing counted
end $$;

revoke all on function public.reserve_tomtom_call(text, integer) from public, anon, authenticated;
grant execute on function public.reserve_tomtom_call(text, integer) to service_role;
