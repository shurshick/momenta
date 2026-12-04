import asyncio
import uuid
from datetime import date, datetime, timedelta, timezone

import pytest
from sqlalchemy import select
from sqlalchemy.exc import IntegrityError

from app.models.media_asset import MediaAsset
from app.models.post import Post
from app.services.challenge_service import current_app_date
from app.services.setting_service import set_setting


@pytest.mark.asyncio
async def test_upload_requires_auth(client):
    response = await client.post("/api/v1/posts")
    assert response.status_code == 401


@pytest.mark.asyncio
async def test_upload_creates_post(client, auth_headers, test_challenge, db_session):
    import io

    from PIL import Image

    img = Image.new("RGB", (100, 100), color="red")
    buf = io.BytesIO()
    img.save(buf, format="JPEG")
    buf.seek(0)
    files = {"media": ("test.jpg", buf, "image/jpeg")}
    data = {"challenge_id": str(test_challenge.id), "caption": "Test post"}
    response = await client.post("/api/v1/posts", files=files, data=data, headers=auth_headers)
    assert response.status_code == 200
    result = response.json()
    assert "id" in result
    asset = await db_session.scalar(
        select(MediaAsset).where(MediaAsset.post_id == uuid.UUID(result["id"]))
    )
    assert asset is not None
    assert asset.size_bytes == len(buf.getvalue())


@pytest.mark.asyncio
@pytest.mark.parametrize("endpoint", ["today", "country/RU", f"user/{uuid.UUID(int=0)}"])
async def test_feed_rejects_non_positive_page_size(client, auth_headers, endpoint):
    response = await client.get(f"/api/v1/feed/{endpoint}?limit=0", headers=auth_headers)
    assert response.status_code == 422


@pytest.mark.asyncio
async def test_invalid_media_record_rolls_back_post(
    client, auth_headers, test_challenge, db_session, monkeypatch
):
    deleted_keys = []

    def invalid_asset(**values):
        return MediaAsset(**(values | {"size_bytes": None}))

    async def record_delete(object_key):
        deleted_keys.append(object_key)

    monkeypatch.setattr("app.api.v1.posts.MediaAsset", invalid_asset)
    monkeypatch.setattr("app.api.v1.posts.delete_object_async", record_delete)
    with pytest.raises(IntegrityError):
        await client.post(
            "/api/v1/posts",
            files={"media": ("test.jpg", b"image", "image/jpeg")},
            data={"challenge_id": str(test_challenge.id)},
            headers=auth_headers,
        )

    assert await db_session.scalar(select(Post.id)) is None
    assert len(deleted_keys) == 1


@pytest.mark.asyncio
async def test_upload_rate_limit_returns_retry_after(
    client, auth_headers, test_challenge, monkeypatch
):
    import io

    from app.services.rate_limit_service import RateLimitResult

    async def deny_request(*args, **kwargs):
        return RateLimitResult(allowed=False, retry_after_seconds=120)

    monkeypatch.setattr("app.api.v1.posts.check_rate_limit", deny_request)
    response = await client.post(
        "/api/v1/posts",
        files={"media": ("test.jpg", io.BytesIO(b"image"), "image/jpeg")},
        data={"challenge_id": str(test_challenge.id)},
        headers=auth_headers,
    )

    assert response.status_code == 429
    assert response.headers["Retry-After"] == "120"


@pytest.mark.asyncio
async def test_failed_post_creation_removes_uploaded_object(
    client, auth_headers, test_challenge, monkeypatch
):
    import io

    deleted_keys = []

    async def fail_create(*args, **kwargs):
        raise ValueError("database rejected post")

    async def record_delete(object_key):
        deleted_keys.append(object_key)

    monkeypatch.setattr("app.api.v1.posts.create_post", fail_create)
    monkeypatch.setattr("app.api.v1.posts.delete_object_async", record_delete)
    response = await client.post(
        "/api/v1/posts",
        files={"media": ("test.jpg", io.BytesIO(b"image"), "image/jpeg")},
        data={"challenge_id": str(test_challenge.id)},
        headers=auth_headers,
    )

    assert response.status_code == 409
    assert len(deleted_keys) == 1
    assert "/original/" in deleted_keys[0]


def test_file_size_preserves_stream_position():
    import io

    from app.api.v1.posts import _file_size

    stream = io.BytesIO(b"123456")
    stream.seek(2)

    assert _file_size(stream) == 6
    assert stream.tell() == 2


@pytest.mark.asyncio
async def test_upload_today_uses_app_date(client, auth_headers, db_session, monkeypatch):
    import io

    from PIL import Image

    from app.models.post import Post

    app_date = date(2026, 7, 8)
    monkeypatch.setattr("app.api.v1.posts.current_app_date", lambda: app_date)

    img = Image.new("RGB", (100, 100), color="green")
    buf = io.BytesIO()
    img.save(buf, format="JPEG")
    buf.seek(0)

    files = {"media": ("today.jpg", buf, "image/jpeg")}
    data = {"challenge_id": "today", "caption": "Today post"}
    response = await client.post("/api/v1/posts", files=files, data=data, headers=auth_headers)

    assert response.status_code == 200
    post = await db_session.get(Post, uuid.UUID(response.json()["id"]))
    assert post is not None
    assert post.challenge_date == app_date


@pytest.mark.asyncio
async def test_second_post_same_day_rejected(
    client, auth_headers, test_challenge, test_user, db_session
):
    from app.models.post import Post

    post = Post(
        id=uuid.uuid4(),
        user_id=test_user.id,
        challenge_id=test_challenge.id,
        challenge_date=current_app_date(),
        media_type="photo",
        original_url="https://example.com/test.jpg",
        status="active",
    )
    db_session.add(post)
    await db_session.commit()
    import io

    from PIL import Image

    img = Image.new("RGB", (100, 100), color="blue")
    buf = io.BytesIO()
    img.save(buf, format="JPEG")
    buf.seek(0)
    files = {"media": ("test2.jpg", buf, "image/jpeg")}
    data = {"challenge_id": str(test_challenge.id), "caption": "Second post"}
    response = await client.post("/api/v1/posts", files=files, data=data, headers=auth_headers)
    assert response.status_code == 409


@pytest.mark.asyncio
async def test_daily_post_limit_allows_configured_number(
    client, auth_headers, test_challenge, test_user, db_session
):
    import io

    from PIL import Image

    from app.models.post import Post

    await set_setting(db_session, "daily_post_limit", "2")
    db_session.add(
        Post(
            id=uuid.uuid4(),
            user_id=test_user.id,
            challenge_id=test_challenge.id,
            challenge_date=current_app_date(),
            media_type="photo",
            original_url="https://example.com/first.jpg",
            status="active",
        )
    )
    await db_session.commit()

    img = Image.new("RGB", (100, 100), color="green")
    buf = io.BytesIO()
    img.save(buf, format="JPEG")
    buf.seek(0)
    files = {"media": ("second.jpg", buf, "image/jpeg")}
    data = {"challenge_id": str(test_challenge.id), "caption": "Second allowed post"}

    response = await client.post("/api/v1/posts", files=files, data=data, headers=auth_headers)

    assert response.status_code == 200


@pytest.mark.asyncio
async def test_daily_post_limit_rejects_after_configured_number(
    client, auth_headers, test_challenge, test_user, db_session
):
    import io

    from PIL import Image

    from app.models.post import Post

    await set_setting(db_session, "daily_post_limit", "2")
    db_session.add_all(
        [
            Post(
                id=uuid.uuid4(),
                user_id=test_user.id,
                challenge_id=test_challenge.id,
                challenge_date=current_app_date(),
                media_type="photo",
                original_url="https://example.com/first.jpg",
                status="active",
            ),
            Post(
                id=uuid.uuid4(),
                user_id=test_user.id,
                challenge_id=test_challenge.id,
                challenge_date=current_app_date(),
                media_type="photo",
                original_url="https://example.com/second.jpg",
                status="processing",
            ),
        ]
    )
    await db_session.commit()

    img = Image.new("RGB", (100, 100), color="blue")
    buf = io.BytesIO()
    img.save(buf, format="JPEG")
    buf.seek(0)
    files = {"media": ("third.jpg", buf, "image/jpeg")}
    data = {"challenge_id": str(test_challenge.id), "caption": "Third rejected post"}

    response = await client.post("/api/v1/posts", files=files, data=data, headers=auth_headers)

    assert response.status_code == 409
    assert response.json()["detail"] == "Лимит 2 моментов в день исчерпан"


@pytest.mark.asyncio
async def test_concurrent_post_creation_respects_daily_limit(
    engine, test_user, test_challenge
):
    if engine.dialect.name != "postgresql":
        pytest.skip("PostgreSQL advisory lock integration test")

    from sqlalchemy.ext.asyncio import AsyncSession, async_sessionmaker

    from app.models.post import Post
    from app.services.post_service import create_post

    session_factory = async_sessionmaker(engine, class_=AsyncSession, expire_on_commit=False)

    async def create(suffix: str):
        async with session_factory() as session:
            return await create_post(
                session,
                test_user.id,
                test_challenge.id,
                current_app_date(),
                "photo",
                f"https://media.test/{suffix}.jpg",
            )

    results = await asyncio.gather(create("first"), create("second"), return_exceptions=True)

    assert sum(isinstance(result, Post) for result in results) == 1
    assert sum(isinstance(result, ValueError) for result in results) == 1


@pytest.mark.asyncio
async def test_feed_returns_today_posts(client, auth_headers):
    response = await client.get("/api/v1/feed/today", headers=auth_headers)
    assert response.status_code == 200
    data = response.json()
    assert "items" in data


@pytest.mark.asyncio
async def test_video_urls_survive_feed_reload(
    client, auth_headers, test_user, test_challenge, db_session
):
    from app.models.post import Post

    post = Post(
        id=uuid.uuid4(),
        user_id=test_user.id,
        challenge_id=test_challenge.id,
        challenge_date=current_app_date(),
        media_type="video",
        original_url="https://media.test/original.mp4",
        preview_url="https://media.test/preview.webp",
        thumb_url="https://media.test/thumb.webp",
        status="active",
    )
    db_session.add(post)
    await db_session.commit()

    feed_response = await client.get("/api/v1/feed/today", headers=auth_headers)
    post_response = await client.get(f"/api/v1/posts/{post.id}", headers=auth_headers)

    assert feed_response.status_code == 200
    feed_item = next(item for item in feed_response.json()["items"] if item["id"] == str(post.id))
    assert feed_item["media_type"] == "video"
    assert feed_item["original_url"] == post.original_url
    assert feed_item["preview_url"] == post.preview_url

    assert post_response.status_code == 200
    assert post_response.json()["original_url"] == post.original_url


@pytest.mark.asyncio
@pytest.mark.parametrize("status", ["hidden", "processing", "failed", "deleted"])
async def test_non_active_post_not_visible_by_id(
    client, auth_headers, test_user, test_challenge, db_session, status
):
    from app.models.post import Post

    post = Post(
        id=uuid.uuid4(),
        user_id=test_user.id,
        challenge_id=test_challenge.id,
        challenge_date=current_app_date(),
        media_type="photo",
        original_url="https://example.com/original.jpg",
        preview_url="https://example.com/preview.webp",
        status=status,
    )
    db_session.add(post)
    await db_session.commit()

    response = await client.get(f"/api/v1/posts/{post.id}", headers=auth_headers)

    assert response.status_code == 404


@pytest.mark.asyncio
async def test_best_returns_highest_rated_active_today_post(
    client, auth_headers, test_user, test_challenge, db_session
):
    from app.models.post import Post

    post = Post(
        id=uuid.uuid4(),
        user_id=test_user.id,
        challenge_id=test_challenge.id,
        challenge_date=current_app_date(),
        media_type="photo",
        original_url="https://example.com/original.jpg",
        preview_url="https://example.com/preview.webp",
        thumb_url="https://example.com/thumb.webp",
        likes_count=5,
        status="active",
    )
    db_session.add(post)
    db_session.add(
        Post(
            id=uuid.uuid4(),
            user_id=test_user.id,
            challenge_id=test_challenge.id,
            challenge_date=current_app_date(),
            media_type="photo",
            original_url="https://example.com/other-original.jpg",
            preview_url="https://example.com/other-preview.webp",
            likes_count=2,
            status="active",
        )
    )
    await db_session.commit()

    response = await client.get("/api/v1/feed/today/best", headers=auth_headers)

    assert response.status_code == 200
    assert response.json()["post"]["id"] == str(post.id)


@pytest.mark.asyncio
async def test_best_random_does_not_fallback_to_previous_day_post(
    client, auth_headers, test_user, test_challenge, db_session
):
    from app.models.post import Post

    post = Post(
        id=uuid.uuid4(),
        user_id=test_user.id,
        challenge_id=test_challenge.id,
        challenge_date=date.today() - timedelta(days=1),
        media_type="photo",
        original_url="https://example.com/original.jpg",
        preview_url="https://example.com/preview.webp",
        thumb_url="https://example.com/thumb.webp",
        status="active",
    )
    db_session.add(post)
    await db_session.commit()

    response = await client.get("/api/v1/feed/today/best-random", headers=auth_headers)

    assert response.status_code == 200
    assert response.json()["post"] is None


@pytest.mark.asyncio
async def test_best_random_ignores_deleted_posts(
    client, auth_headers, test_user, test_challenge, db_session
):
    from app.models.post import Post

    post = Post(
        id=uuid.uuid4(),
        user_id=test_user.id,
        challenge_id=test_challenge.id,
        challenge_date=current_app_date(),
        media_type="photo",
        original_url="https://example.com/original.jpg",
        preview_url="https://example.com/preview.webp",
        status="deleted",
    )
    db_session.add(post)
    await db_session.commit()

    response = await client.get("/api/v1/feed/today/best-random", headers=auth_headers)

    assert response.status_code == 200
    assert response.json()["post"] is None


@pytest.mark.asyncio
async def test_feed_first_page_contains_newest_active_post(
    client, auth_headers, test_user, test_challenge, db_session
):
    from app.models.post import Post

    older = Post(
        id=uuid.uuid4(),
        user_id=test_user.id,
        challenge_id=test_challenge.id,
        challenge_date=current_app_date(),
        media_type="photo",
        original_url="https://example.com/older.jpg",
        preview_url="https://example.com/older.webp",
        status="active",
    )
    newer = Post(
        id=uuid.uuid4(),
        user_id=test_user.id,
        challenge_id=test_challenge.id,
        challenge_date=current_app_date(),
        media_type="photo",
        original_url="https://example.com/newer.jpg",
        preview_url="https://example.com/newer.webp",
        status="active",
    )
    db_session.add_all([older, newer])
    await db_session.commit()

    response = await client.get("/api/v1/feed/today?limit=20", headers=auth_headers)

    assert response.status_code == 200
    ids = [item["id"] for item in response.json()["items"]]
    assert str(newer.id) in ids


@pytest.mark.asyncio
async def test_today_feed_does_not_include_previous_days_when_today_empty(
    client, auth_headers, test_user, test_challenge, db_session
):
    from app.models.post import Post

    post = Post(
        id=uuid.uuid4(),
        user_id=test_user.id,
        challenge_id=test_challenge.id,
        challenge_date=current_app_date() - timedelta(days=1),
        media_type="photo",
        original_url="https://example.com/recent.jpg",
        preview_url="https://example.com/recent.webp",
        status="active",
    )
    db_session.add(post)
    await db_session.commit()

    response = await client.get("/api/v1/feed/today?limit=20", headers=auth_headers)

    assert response.status_code == 200
    assert response.json()["items"] == []


@pytest.mark.asyncio
async def test_today_feed_accepts_z_cursor(
    client, auth_headers, test_user, test_challenge, db_session
):
    from app.models.post import Post

    post = Post(
        id=uuid.uuid4(),
        user_id=test_user.id,
        challenge_id=test_challenge.id,
        challenge_date=current_app_date(),
        media_type="photo",
        original_url="https://example.com/newer.jpg",
        preview_url="https://example.com/newer.webp",
        status="active",
    )
    db_session.add(post)
    await db_session.commit()

    response = await client.get(
        "/api/v1/feed/today?cursor=2999-01-01T00:00:00Z",
        headers=auth_headers,
    )

    assert response.status_code == 200
    assert response.json()["items"][0]["id"] == str(post.id)


@pytest.mark.asyncio
async def test_today_feed_cursor_keeps_posts_with_same_timestamp(
    client, auth_headers, test_user, test_challenge, db_session
):
    from app.models.post import Post

    created_at = datetime(2026, 7, 10, 12, 0, tzinfo=timezone.utc)
    posts = [
        Post(
            id=uuid.uuid4(),
            user_id=test_user.id,
            challenge_id=test_challenge.id,
            challenge_date=current_app_date(),
            media_type="photo",
            original_url=f"https://example.com/{index}.jpg",
            preview_url=f"https://example.com/{index}.webp",
            status="active",
            created_at=created_at,
        )
        for index in range(3)
    ]
    db_session.add_all(posts)
    await db_session.commit()

    first = await client.get("/api/v1/feed/today?limit=2", headers=auth_headers)
    second = await client.get(
        "/api/v1/feed/today",
        headers=auth_headers,
        params={"limit": 2, "cursor": first.json()["next_cursor"]},
    )

    returned_ids = [item["id"] for item in first.json()["items"] + second.json()["items"]]
    assert len(returned_ids) == 3
    assert set(returned_ids) == {str(post.id) for post in posts}


@pytest.mark.asyncio
async def test_malformed_post_id_returns_validation_error(client, auth_headers):
    response = await client.get("/api/v1/posts/not-a-uuid", headers=auth_headers)
    assert response.status_code == 422


@pytest.mark.asyncio
async def test_malformed_feed_cursor_does_not_crash(client, auth_headers):
    response = await client.get(
        "/api/v1/feed/today",
        headers=auth_headers,
        params={"cursor": "not-a-cursor|not-a-uuid"},
    )
    assert response.status_code == 200


@pytest.mark.asyncio
async def test_like_and_report_reject_inactive_post(
    client, auth_headers, test_user, test_challenge, db_session
):
    from app.models.post import Post

    post = Post(
        id=uuid.uuid4(),
        user_id=test_user.id,
        challenge_id=test_challenge.id,
        challenge_date=current_app_date(),
        media_type="photo",
        original_url="https://example.com/inactive.jpg",
        status="deleted",
    )
    db_session.add(post)
    await db_session.commit()

    like = await client.post(f"/api/v1/posts/{post.id}/like", headers=auth_headers)
    report = await client.post(
        f"/api/v1/posts/{post.id}/report",
        headers=auth_headers,
        json={"reason": "spam"},
    )

    assert like.status_code == 404
    assert report.status_code == 404


@pytest.mark.asyncio
async def test_like_recalculates_drifted_counter(
    client,
    auth_headers,
    test_user,
    test_challenge,
    db_session,
):
    from app.models.post import Post

    post = Post(
        id=uuid.uuid4(),
        user_id=test_user.id,
        challenge_id=test_challenge.id,
        challenge_date=current_app_date(),
        media_type="photo",
        original_url="https://example.com/drift.jpg",
        likes_count=99,
        status="active",
    )
    db_session.add(post)
    await db_session.commit()

    response = await client.post(f"/api/v1/posts/{post.id}/like", headers=auth_headers)

    assert response.status_code == 200
    assert response.json()["likes_count"] == 1


@pytest.mark.asyncio
async def test_like_unlike_counter_service(
    client,
    auth_headers,
    test_user,
    test_challenge,
    db_session,
):
    from app.models.post import Post

    post = Post(
        id=uuid.uuid4(),
        user_id=test_user.id,
        challenge_id=test_challenge.id,
        challenge_date=current_app_date(),
        media_type="photo",
        original_url="https://example.com/counter.jpg",
        status="active",
    )
    db_session.add(post)
    await db_session.commit()

    like_response = await client.post(f"/api/v1/posts/{post.id}/like", headers=auth_headers)
    assert like_response.status_code == 200
    assert like_response.json()["likes_count"] == 1
    await db_session.refresh(post)
    assert post.likes_count == 1

    unlike_response = await client.delete(f"/api/v1/posts/{post.id}/like", headers=auth_headers)
    assert unlike_response.status_code == 200
    assert unlike_response.json()["likes_count"] == 0
    await db_session.refresh(post)
    assert post.likes_count == 0


@pytest.mark.asyncio
async def test_comment_create_delete_counter_service(
    client,
    auth_headers,
    test_user,
    test_challenge,
    db_session,
):
    from app.models.post import Post

    post = Post(
        id=uuid.uuid4(),
        user_id=test_user.id,
        challenge_id=test_challenge.id,
        challenge_date=current_app_date(),
        media_type="photo",
        original_url="https://example.com/comments.jpg",
        comments_count=99,
        status="active",
    )
    db_session.add(post)
    await db_session.commit()

    create_response = await client.post(
        f"/api/v1/posts/{post.id}/comments",
        headers=auth_headers,
        json={"text": "hello"},
    )
    assert create_response.status_code == 200
    comment_id = create_response.json()["id"]
    await db_session.refresh(post)
    assert post.comments_count == 1

    delete_response = await client.delete(
        f"/api/v1/posts/{post.id}/comments/{comment_id}",
        headers=auth_headers,
    )
    assert delete_response.status_code == 200
    await db_session.refresh(post)
    assert post.comments_count == 0


@pytest.mark.asyncio
async def test_soft_delete_post_updates_counts(
    client,
    auth_headers,
    test_user,
    test_challenge,
    db_session,
):
    from app.models.post import Post

    post = Post(
        id=uuid.uuid4(),
        user_id=test_user.id,
        challenge_id=test_challenge.id,
        challenge_date=current_app_date(),
        media_type="photo",
        original_url="https://example.com/delete-counts.jpg",
        status="active",
    )
    db_session.add(post)
    await db_session.commit()

    before = await client.get("/api/v1/me/profile", headers=auth_headers)
    assert before.status_code == 200
    assert before.json()["moments_count"] == 1

    delete_response = await client.delete(f"/api/v1/posts/{post.id}", headers=auth_headers)
    assert delete_response.status_code == 200
    await db_session.refresh(post)
    assert post.status == "deleted"

    after = await client.get("/api/v1/me/profile", headers=auth_headers)
    assert after.status_code == 200
    assert after.json()["moments_count"] == 0


@pytest.mark.asyncio
async def test_delete_post_is_rejected_after_configured_window(
    client,
    auth_headers,
    test_user,
    test_challenge,
    db_session,
):
    from app.models.post import Post

    await set_setting(db_session, "post_delete_window_minutes", "60")
    post = Post(
        id=uuid.uuid4(),
        user_id=test_user.id,
        challenge_id=test_challenge.id,
        challenge_date=current_app_date(),
        media_type="photo",
        original_url="https://example.com/old.jpg",
        status="active",
        created_at=datetime.now(timezone.utc) - timedelta(minutes=61),
    )
    db_session.add(post)
    await db_session.commit()

    response = await client.delete(f"/api/v1/posts/{post.id}", headers=auth_headers)

    assert response.status_code == 403


@pytest.mark.asyncio
async def test_delete_post_uses_configured_window(
    client,
    auth_headers,
    test_user,
    test_challenge,
    db_session,
):
    from app.models.post import Post

    await set_setting(db_session, "post_delete_window_minutes", "120")
    post = Post(
        id=uuid.uuid4(),
        user_id=test_user.id,
        challenge_id=test_challenge.id,
        challenge_date=current_app_date(),
        media_type="photo",
        original_url="https://example.com/recent.jpg",
        status="active",
        created_at=datetime.now(timezone.utc) - timedelta(minutes=90),
    )
    db_session.add(post)
    await db_session.commit()

    response = await client.delete(f"/api/v1/posts/{post.id}", headers=auth_headers)

    assert response.status_code == 200
    assert response.json()["status"] == "deleted"
