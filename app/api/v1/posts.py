import asyncio
import logging
import os
import uuid

from fastapi import APIRouter, Depends, File, Form, HTTPException, UploadFile
from sqlalchemy import select
from sqlalchemy.exc import IntegrityError
from sqlalchemy.ext.asyncio import AsyncSession

from app.api.v1.auth import get_current_user_id
from app.config import settings
from app.db import get_db
from app.models.bookmark import Bookmark
from app.models.challenge import Challenge
from app.models.media_asset import MediaAsset
from app.models.reaction import Reaction
from app.models.user import User
from app.schemas.post import CreatePostResponse
from app.services.challenge_service import (
    current_app_date,
    get_challenge_by_id,
    get_or_create_today_challenge,
)
from app.services.post_service import (
    assert_can_create_post,
    can_delete_post,
    create_post,
    get_delete_window_minutes,
    get_post_by_id,
    increment_views,
    soft_delete_post,
)
from app.services.rate_limit_service import check_rate_limit
from app.services.s3_service import delete_object_async, make_object_key, upload_fileobj_async

router = APIRouter(prefix="/api/v1/posts", tags=["posts"])
logger = logging.getLogger(__name__)


@router.post("", response_model=CreatePostResponse)
async def upload_post(
    challenge_id: str = Form(...),
    media: UploadFile = File(...),
    caption: str | None = Form(None),
    country: str | None = Form(None, max_length=2, pattern=r"^[a-zA-Z]{2}$"),
    city: str | None = Form(None, max_length=100),
    user_id: str = Depends(get_current_user_id),
    db: AsyncSession = Depends(get_db),
):
    rate_limit = await check_rate_limit(
        "upload",
        user_id,
        settings.rate_limit_upload_per_hour,
        3600,
    )
    if not rate_limit.allowed:
        raise HTTPException(
            status_code=429,
            detail="Too many uploads",
            headers={"Retry-After": str(rate_limit.retry_after_seconds)},
        )
    if not media.content_type:
        raise HTTPException(status_code=400, detail="Could not determine media type")
    allowed = settings.allowed_image_types + settings.allowed_video_types
    if media.content_type not in allowed:
        raise HTTPException(status_code=400, detail=f"Media type {media.content_type} not allowed")
    max_size = settings.media_max_image_mb * 1024 * 1024
    if media.content_type.startswith("video/"):
        max_size = settings.media_max_video_mb * 1024 * 1024
    media_size = await asyncio.to_thread(_file_size, media.file)
    if media_size == 0:
        raise HTTPException(status_code=400, detail="File is empty")
    if media_size > max_size:
        raise HTTPException(status_code=400, detail="File too large")
    await media.seek(0)
    challenge: Challenge | None
    if challenge_id == "today":
        challenge = await get_or_create_today_challenge(db, current_app_date())
    else:
        try:
            challenge_uuid = uuid.UUID(challenge_id)
        except ValueError:
            raise HTTPException(status_code=422, detail="Invalid challenge id")
        challenge = await get_challenge_by_id(db, challenge_uuid)
    if not challenge:
        raise HTTPException(status_code=404, detail="Challenge not found")
    current_user_uuid = uuid.UUID(user_id)
    try:
        await assert_can_create_post(db, current_user_uuid, challenge.challenge_date)
    except ValueError as e:
        raise HTTPException(status_code=409, detail=str(e))

    media_type = "photo" if media.content_type.startswith("image/") else "video"
    ext = _safe_extension(media.filename, media.content_type)
    post_id = uuid.uuid4()
    object_key = make_object_key(challenge.challenge_date, str(post_id), "original", ext)
    public_url = await upload_fileobj_async(media.file, object_key, media.content_type)
    try:
        post = await create_post(
            db,
            current_user_uuid,
            challenge.id,
            challenge.challenge_date,
            media_type,
            public_url,
            caption=caption,
            country=country.upper() if country else None,
            city=city,
            post_id=post_id,
            original_asset=MediaAsset(
                owner_user_id=current_user_uuid,
                storage_bucket=settings.s3_bucket,
                object_key=object_key,
                public_url=public_url,
                media_type=media_type,
                mime_type=media.content_type,
                size_bytes=media_size,
                status="uploaded",
            ),
        )
        return {"id": str(post.id), "status": post.status}
    except ValueError as e:
        await _delete_failed_upload(object_key)
        raise HTTPException(status_code=409, detail=str(e))
    except IntegrityError:
        await _delete_failed_upload(object_key)
        raise


def _file_size(fileobj) -> int:
    position = fileobj.tell()
    fileobj.seek(0, os.SEEK_END)
    size = fileobj.tell()
    fileobj.seek(position)
    return size


async def _delete_failed_upload(object_key: str) -> None:
    try:
        await delete_object_async(object_key)
    except Exception:
        logger.exception("Failed to remove orphan upload: key=%s", object_key)


@router.get("/{post_id}")
async def get_post(
    post_id: uuid.UUID,
    user_id: str = Depends(get_current_user_id),
    db: AsyncSession = Depends(get_db),
):
    post = await get_post_by_id(db, post_id)
    if not post or post.status != "active":
        raise HTTPException(status_code=404)
    await increment_views(db, post.id)
    user_result = await db.execute(select(User).where(User.id == post.user_id))
    user = user_result.scalar_one_or_none()
    is_liked = False
    bookmark = None
    if user_id:
        likes_result = await db.execute(
            select(Reaction).where(
                Reaction.post_id == post.id,
                Reaction.user_id == uuid.UUID(user_id),
                Reaction.type == "like",
            )
        )
        is_liked = likes_result.scalar_one_or_none() is not None
        bookmark = await db.scalar(
            select(Bookmark).where(
                Bookmark.post_id == post.id,
                Bookmark.user_id == uuid.UUID(user_id),
            )
        )
    return {
        "id": str(post.id),
        "user": {
            "id": str(post.user_id),
            "username": user.username if user else "unknown",
            "display_name": user.display_name if user else "Unknown",
            "avatar_url": user.avatar_url if user else None,
            "avatar_key": user.avatar_key if user else None,
        },
        "media_type": post.media_type,
        "original_url": post.original_url,
        "preview_url": post.preview_url,
        "thumb_url": post.thumb_url,
        "caption": post.caption,
        "country": post.country,
        "city": post.city,
        "likes_count": post.likes_count,
        "comments_count": post.comments_count,
        "views_count": post.views_count,
        "created_at": post.created_at,
        "is_liked": is_liked,
        "is_bookmarked": bookmark is not None,
        "bookmarked_at": bookmark.created_at if bookmark else None,
        "is_mine": uuid.UUID(user_id) == post.user_id,
        "can_delete": can_delete_post(
            post,
            uuid.UUID(user_id),
            await get_delete_window_minutes(db),
        ),
    }


@router.delete("/{post_id}")
async def delete_post(
    post_id: uuid.UUID,
    user_id: str = Depends(get_current_user_id),
    db: AsyncSession = Depends(get_db),
):
    post = await get_post_by_id(db, post_id)
    current_user_id = uuid.UUID(user_id)
    if not post or post.status == "deleted":
        raise HTTPException(status_code=404, detail="Post not found")
    if post.user_id != current_user_id:
        raise HTTPException(status_code=403, detail="You can delete only your own post")
    delete_window_minutes = await get_delete_window_minutes(db)
    if not can_delete_post(post, current_user_id, delete_window_minutes):
        raise HTTPException(
            status_code=403,
            detail=f"Post can be deleted only within {delete_window_minutes} minutes",
        )
    success = await soft_delete_post(db, post_id, current_user_id)
    if not success:
        raise HTTPException(status_code=404, detail="Post not found")
    return {"status": "deleted"}


def _safe_extension(filename: str | None, content_type: str) -> str:
    extension_by_type = {
        "image/jpeg": "jpg",
        "image/png": "png",
        "image/webp": "webp",
        "video/mp4": "mp4",
        "video/quicktime": "mov",
        "video/webm": "webm",
    }
    if content_type in extension_by_type:
        return extension_by_type[content_type]
    if filename and "." in filename:
        candidate = filename.rsplit(".", 1)[-1].lower()
        if candidate.isalnum() and len(candidate) <= 8:
            return candidate
    return "bin"
