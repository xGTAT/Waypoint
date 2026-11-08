-- 003_delete_saved_data.sql  (PREPARED, NOT APPLIED to any database)
-- Deletes one user's saved places and category settings in a single transaction.
-- Called only by the backend with the service role, after the backend has checked
-- the confirmation phrase and the caller's identity. Not callable by app users.
create or replace function public.delete_saved_data(p_user_id uuid)
returns void
language plpgsql
security invoker
set search_path = public
as $$
begin
  delete from public.places where user_id = p_user_id;
  -- calendar_events.category_id references event_categories with no ON DELETE rule, so an event that still points at one of this
  -- user's categories would make the delete below fail and roll the whole call back. Events keep their rows and fall back to the
  -- general buffer, the same way they lose a deleted place.
  update public.calendar_events set category_id = null where user_id = p_user_id and category_id is not null;
  delete from public.event_categories where user_id = p_user_id;
end;
$$;

revoke all on function public.delete_saved_data(uuid) from public, anon, authenticated;
grant execute on function public.delete_saved_data(uuid) to service_role;

-- Before applying (read-only, run in the SQL editor):
--   select count(*) from public.calendar_events where category_id is not null;     -- events the null-out above would touch
--   select proname from pg_proc where proname = 'delete_saved_data';                -- empty until applied
-- Rollback (removes only this function, no data):
--   drop function if exists public.delete_saved_data(uuid);
