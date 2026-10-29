"""Migration 007 (plan_observation fields) shape checks: additive columns only,
backfill before index, and nothing destructive."""
import pathlib

SQL = (pathlib.Path(__file__).resolve().parents[1] / "migrations" / "007_plan_observation_fields.sql").read_text()


def test_adds_columns_nondestructively():
    assert "add column if not exists provider" in SQL
    assert "add column if not exists route_key" in SQL
    assert "add column if not exists observed_dow" in SQL
    assert "add column if not exists observed_hour" in SQL
    assert "drop column" not in SQL.lower()
    assert "drop table" not in SQL.lower()


def test_backfill_before_index():
    assert SQL.index("update public.plan_observations") < SQL.index("create index")


def test_default_provider_is_tomtom():
    assert "provider text not null default 'tomtom'" in SQL
