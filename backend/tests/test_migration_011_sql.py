"""Migration 011 (per-user daily TomTom cap) shape checks: additive only, both counters
in one statement, and the function closed to anon/authenticated."""
import pathlib

SQL = (pathlib.Path(__file__).resolve().parents[1] / "migrations" / "011_user_daily_tomtom_cap.sql").read_text()


def test_creates_the_per_user_table_additively():
    assert "create table if not exists public.api_usage_user_day" in SQL
    assert "primary key (user_id, day)" in SQL
    assert "enable row level security" in SQL
    assert "drop table" not in SQL.lower()
    assert "drop column" not in SQL.lower()


def test_one_statement_counts_both_budgets():
    assert "create or replace function public.reserve_tomtom_call_for_user" in SQL
    assert SQL.count("insert into public.api_usage") == 2      # user-day row and monthly row
    assert "return 'user_limit'" in SQL and "return 'global_limit'" in SQL and "return 'ok'" in SQL


def test_a_refused_call_is_not_counted():
    # monthly budget gone: the user's daily slot is given back before returning
    give_back = SQL.index("tomtom_calls - 1")
    assert give_back < SQL.index("return 'global_limit'")


def test_only_the_service_role_may_call_it():
    assert "revoke all on function public.reserve_tomtom_call_for_user" in SQL
    assert "from public, anon, authenticated" in SQL
    assert "grant execute on function public.reserve_tomtom_call_for_user" in SQL
    assert "to service_role" in SQL
