-- 006_place_dedupe_and_event_deletions.sql
-- 1) Merge duplicate saved places (same user, same name ignoring case/spaces): keep
--    the row the most events point at (oldest breaks ties), repoint the rest, delete
--    the losers. Idempotent: with no duplicates left it does nothing.
-- 2) Unique index so a duplicate name can never be saved again (case-insensitive).
-- 3) calendar_deletions: tombstones for events the user deleted in the app, so the
--    Google sync never re-adds them. Additive only; touches no other tables.

do $$
declare r record;
begin
  for r in (
    select p.user_id, lower(btrim(p.name)) as n,
           array_agg(p.id order by coalesce(rc.cnt, 0) desc, p.created_at, p.id) as ids
    from public.places p
    left join (
      select place_id, count(*) as cnt from public.calendar_events group by place_id
    ) rc on rc.place_id = p.id
    group by p.user_id, lower(btrim(p.name))
    having count(*) > 1
  ) loop
    update public.calendar_events
      set place_id = r.ids[1]
      where place_id = any(r.ids[2:array_length(r.ids, 1)]);
    delete from public.places where id = any(r.ids[2:array_length(r.ids, 1)]);
  end loop;
end $$;

create unique index if not exists places_user_name_uniq
  on public.places (user_id, lower(btrim(name)));

create table if not exists public.calendar_deletions (
  user_id uuid not null references public.users(id) on delete cascade,
  gcal_event_id text not null,
  deleted_at timestamptz not null default now(),
  primary key (user_id, gcal_event_id)
);
alter table public.calendar_deletions enable row level security;
drop policy if exists "calendar_deletions_owner" on public.calendar_deletions;
create policy "calendar_deletions_owner" on public.calendar_deletions
  for all using (auth.uid() = user_id) with check (auth.uid() = user_id);
