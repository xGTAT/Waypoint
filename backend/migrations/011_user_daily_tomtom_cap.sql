-- Per-user daily TomTom allowance. The global monthly counter (002_api_usage.sql) stays as
-- the backstop for the whole service; this stops one account from spending all of it.
--
-- Both counters move in one statement, so concurrent requests cannot overshoot, and a call
-- that is refused (daily or monthly) is not counted anywhere.
create table if not exists public.api_usage_user_day (
  user_id uuid not null,
  day date not null,                   -- UTC calendar day
  tomtom_calls integer not null default 0,
  primary key (user_id, day)
);
alter table public.api_usage_user_day enable row level security;   -- no policies: service role only

create or replace function public.reserve_tomtom_call_for_user(
  p_user uuid, p_day date, p_month text, p_user_limit integer, p_global_limit integer
)
returns text                          -- 'ok' | 'user_limit' | 'global_limit'
language plpgsql
security definer
set search_path = public
as $$
declare n integer;
        m integer;
begin
  insert into public.api_usage_user_day(user_id, day, tomtom_calls) values (p_user, p_day, 1)
  on conflict (user_id, day) do update
    set tomtom_calls = public.api_usage_user_day.tomtom_calls + 1
    where public.api_usage_user_day.tomtom_calls < p_user_limit
  returning tomtom_calls into n;
  if n is null then
    return 'user_limit';               -- this account is done for the day; nothing counted
  end if;

  insert into public.api_usage(month, tomtom_calls) values (p_month, 1)
  on conflict (month) do update
    set tomtom_calls = public.api_usage.tomtom_calls + 1
    where public.api_usage.tomtom_calls < p_global_limit
  returning tomtom_calls into m;
  if m is null then
    update public.api_usage_user_day
      set tomtom_calls = public.api_usage_user_day.tomtom_calls - 1
      where user_id = p_user and day = p_day;   -- give the slot back: no TomTom call is made
    return 'global_limit';
  end if;
  return 'ok';
end $$;

revoke all on function public.reserve_tomtom_call_for_user(uuid, date, text, integer, integer)
  from public, anon, authenticated;
grant execute on function public.reserve_tomtom_call_for_user(uuid, date, text, integer, integer)
  to service_role;
