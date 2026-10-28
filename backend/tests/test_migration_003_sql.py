import pathlib

SQL = (pathlib.Path(__file__).resolve().parents[1] / "migrations" / "003_delete_saved_data.sql").read_text(encoding="utf-8")


def test_events_are_detached_from_the_categories_before_they_are_deleted():
    null_out = SQL.index("update public.calendar_events set category_id = null")
    delete_cats = SQL.index("delete from public.event_categories")
    assert null_out < delete_cats


def test_the_null_out_is_scoped_to_the_one_user():
    line = next(l for l in SQL.splitlines() if l.strip().startswith("update public.calendar_events"))
    assert "user_id = p_user_id" in line


def test_function_stays_service_role_only():
    assert "revoke all on function public.delete_saved_data(uuid) from public, anon, authenticated;" in SQL
    assert "grant execute on function public.delete_saved_data(uuid) to service_role;" in SQL
