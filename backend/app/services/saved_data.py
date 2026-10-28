"""Atomic saved-data delete via DB function (migration 003).

Routed at DELETE /data/saved (needs the confirmation header). Migration 003 is not applied to the live
database, and the capability is off unless SAVED_DATA_RPC_ENABLED=true. The user id always comes
from verified auth, never from the request body.
"""
import logging
import os

log = logging.getLogger(__name__)


class CapabilityOff(Exception):
    pass


def rpc_enabled() -> bool:
    return os.environ.get("SAVED_DATA_RPC_ENABLED", "").strip().lower() == "true"


def delete_saved_data_atomic(db, user_id: str) -> None:
    if not rpc_enabled():
        raise CapabilityOff("saved-data delete is not available")
    try:
        db.rpc("delete_saved_data", {"p_user_id": str(user_id)}).execute()
    except Exception as exc:
        log.error("delete_saved_data rpc failed: %s", type(exc).__name__)
        raise
