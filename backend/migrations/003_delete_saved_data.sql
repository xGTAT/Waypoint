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
  delete from public.event_categories where user_id = p_user_id;
end;
$$;

revoke all on function public.delete_saved_data(uuid) from public, anon, authenticated;
grant execute on function public.delete_saved_data(uuid) to service_role;
