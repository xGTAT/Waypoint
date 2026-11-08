"""
app/api/preferences.py — Event category CRUD endpoints.

Users can create, read, update, and delete their own event categories.
Each category has a custom buffer_minutes value that feeds into the
departure time calculation.
"""

from fastapi import APIRouter, Header, HTTPException, Depends
from app.core.idempotency import run_once
from pydantic import BaseModel

from app.core.database import get_service_client
from app.core.security import CurrentUser

router = APIRouter(prefix="/preferences", tags=["Preferences"])


# ── Schemas ────────────────────────────────────────────────────────────────

class CategoryCreate(BaseModel):
    name: str
    buffer_minutes: int = 10

class CategoryUpdate(BaseModel):
    buffer_minutes: int

class CategoryOut(BaseModel):
    id: int
    name: str
    buffer_minutes: int
    is_default: bool


# ── Endpoints ──────────────────────────────────────────────────────────────

@router.get("/categories", response_model=list[CategoryOut])
async def list_categories(user: CurrentUser):
    """List all event categories for the authenticated user."""
    client = get_service_client()
    result = (
        client.table("event_categories")
        .select("id, name, buffer_minutes, is_default")
        .eq("user_id", user["sub"])
        .execute()
    )
    return result.data


@router.post("/categories", response_model=CategoryOut, status_code=201)
async def create_category(
    body: CategoryCreate,
    user: CurrentUser,
    idempotency_key: str | None = Header(default=None, alias="Idempotency-Key", max_length=64),
):
    """Create a new event category. An Idempotency-Key makes retries return the first result."""

    async def handler():
        client = get_service_client()
        result = (
            client.table("event_categories")
            .insert({
                "user_id": user["sub"],
                "name": body.name,
                "buffer_minutes": body.buffer_minutes,
            })
            .execute()
        )
        return result.data[0]

    return await run_once(user["sub"], "categories", idempotency_key, body.model_dump(), handler)


@router.patch("/categories/{category_id}", response_model=CategoryOut)
async def update_category(category_id: int, body: CategoryUpdate, user: CurrentUser):
    """Update the buffer_minutes for an existing category."""
    client = get_service_client()
    result = (
        client.table("event_categories")
        .update({"buffer_minutes": body.buffer_minutes})
        .eq("id", category_id)
        .eq("user_id", user["sub"])
        .execute()
    )
    if not result.data:
        raise HTTPException(status_code=404, detail="Category not found.")
    return result.data[0]


@router.delete("/categories/{category_id}", status_code=204)
async def delete_category(category_id: int, user: CurrentUser):
    """Delete an event category. Cannot delete the default category."""
    client = get_service_client()

    # Prevent deletion of the default category
    check = (
        client.table("event_categories")
        .select("is_default")
        .eq("id", category_id)
        .eq("user_id", user["sub"])
        .execute()
    )
    if not check.data:
        raise HTTPException(status_code=404, detail="Category not found.")
    if check.data[0]["is_default"]:
        raise HTTPException(status_code=400, detail="Cannot delete the default category.")

    try:
        client.table("event_categories").delete().eq("id", category_id).eq("user_id", user["sub"]).execute()
    except Exception as exc:  # classify only the known FK case, re-raise the rest
        if getattr(exc, "code", None) == "23503":
            # calendar_events.category_id has no ON DELETE rule, so an event still using this category blocks the delete
            raise HTTPException(status_code=409, detail="This category is still used by some events.") from exc
        raise
