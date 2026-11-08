import os
from app.core.config import Settings


def test_traffic_enabled_by_default():
    assert Settings(_env_file=None).traffic_enabled is True


def test_traffic_flag_can_be_switched_off(monkeypatch):
    monkeypatch.setenv("TRAFFIC_ENABLED", "false")
    assert Settings(_env_file=None).traffic_enabled is False
