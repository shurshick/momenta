import pytest


@pytest.mark.asyncio
async def test_admin_login_page(client):
    response = await client.get("/admin/login")
    assert response.status_code == 200
    assert "Momenta" in response.text


@pytest.mark.asyncio
async def test_normal_user_cannot_access_admin(client, auth_headers):
    response = await client.get("/admin/")
    assert response.status_code in (303, 401, 403)


@pytest.mark.asyncio
async def test_admin_can_create_challenge(client, test_admin, db_session):
    from app.security import create_access_token

    token = create_access_token({"sub": str(test_admin.id), "role": "admin", "type": "admin"})
    cookies = {"admin_token": token}
    import httpx

    async with httpx.AsyncClient(transport=client._transport, base_url="http://test") as ac:
        ac.cookies = cookies
        from datetime import date, timedelta

        tomorrow = (date.today() + timedelta(days=1)).isoformat()
        response = await ac.post(
            "/admin/challenges/create",
            data={
                "challenge_date": tomorrow,
                "title_ru": "Admin Challenge",
                "status": "active",
            },
        )
        assert response.status_code == 303


@pytest.mark.asyncio
async def test_admin_can_hide_post(client, test_admin, test_user, test_challenge, db_session):
    import uuid
    from datetime import date

    from app.models.post import Post
    from app.security import create_access_token

    post = Post(
        id=uuid.uuid4(),
        user_id=test_user.id,
        challenge_id=test_challenge.id,
        challenge_date=date.today(),
        media_type="photo",
        original_url="https://example.com/test.jpg",
        status="active",
    )
    db_session.add(post)
    await db_session.commit()
    token = create_access_token({"sub": str(test_admin.id), "role": "admin", "type": "admin"})
    import httpx

    async with httpx.AsyncClient(transport=client._transport, base_url="http://test") as ac:
        ac.cookies = {"admin_token": token}
        response = await ac.post(f"/admin/posts/{post.id}/hide")
        assert response.status_code == 303
    await db_session.refresh(post)
    assert post.status == "hidden"


@pytest.mark.asyncio
async def test_admin_can_retry_failed_media(
    client, test_admin, test_user, test_challenge, db_session
):
    import uuid
    from datetime import date, datetime, timezone

    from app.models.post import Post
    from app.security import create_access_token

    post = Post(
        id=uuid.uuid4(),
        user_id=test_user.id,
        challenge_id=test_challenge.id,
        challenge_date=date.today(),
        media_type="photo",
        original_url="https://example.com/broken.jpg",
        status="failed",
        processing_attempts=3,
        last_error="RuntimeError: broken",
        processed_at=datetime.now(timezone.utc),
    )
    db_session.add(post)
    await db_session.commit()
    token = create_access_token({"sub": str(test_admin.id), "role": "admin", "type": "admin"})
    import httpx

    async with httpx.AsyncClient(transport=client._transport, base_url="http://test") as ac:
        ac.cookies = {"admin_token": token}
        response = await ac.post(f"/admin/posts/{post.id}/retry-media")
        assert response.status_code == 303
    await db_session.refresh(post)
    assert post.status == "processing"
    assert post.processing_attempts == 0
    assert post.last_error is None
    assert post.processed_at is None


@pytest.mark.asyncio
async def test_admin_action_creates_audit_log(client, test_admin, db_session):
    from sqlalchemy import select

    from app.models.audit_log import AuditLog
    from app.security import create_access_token

    token = create_access_token({"sub": str(test_admin.id), "role": "admin", "type": "admin"})
    import httpx

    async with httpx.AsyncClient(transport=client._transport, base_url="http://test") as ac:
        ac.cookies = {"admin_token": token}
        response = await ac.post("/admin/system/flush-feed")
        assert response.status_code == 303
    result = await db_session.execute(select(AuditLog).where(AuditLog.action == "flush_feed_cache"))
    log = result.scalar_one_or_none()
    assert log is not None


@pytest.mark.asyncio
async def test_admin_can_dismiss_and_filter_reports(
    client, test_admin, test_user, test_challenge, db_session
):
    from app.models.post import Post
    from app.models.report import Report
    from app.security import create_access_token

    post = Post(
        user_id=test_user.id,
        challenge_id=test_challenge.id,
        challenge_date=test_challenge.challenge_date,
        media_type="photo",
        original_url="https://example.com/photo.jpg",
    )
    db_session.add(post)
    await db_session.flush()
    report = Report(post_id=post.id, user_id=test_user.id, reason="test dismissal")
    legacy = Report(
        post_id=post.id, user_id=test_admin.id, reason="legacy dismissal", status="rejected"
    )
    db_session.add_all([report, legacy])
    await db_session.commit()
    client.cookies.set(
        "admin_token", create_access_token({"sub": str(test_admin.id), "type": "admin"})
    )

    form = await client.get("/admin/reports", params={"status_filter": "new"})
    assert form.status_code == 200
    assert 'name="action" value="dismissed"' in form.text
    result = await client.post(f"/admin/reports/{report.id}/resolve", data={"action": "dismissed"})
    assert result.status_code == 303
    await db_session.refresh(report)
    assert report.status == "dismissed"
    assert report.reviewed_by == test_admin.id

    for status in ("dismissed", "rejected"):
        filtered = await client.get("/admin/reports", params={"status_filter": status})
        assert filtered.status_code == 200
        assert 'value="dismissed" selected' in filtered.text
        assert "test dismissal" in filtered.text
        assert "legacy dismissal" in filtered.text
    new = await client.get("/admin/reports", params={"status_filter": "new"})
    assert "test dismissal" not in new.text


@pytest.mark.asyncio
async def test_admin_user_role_form_has_explicit_submit(client, test_admin, test_user, db_session):
    from app.security import create_access_token

    client.cookies.set(
        "admin_token", create_access_token({"sub": str(test_admin.id), "type": "admin"})
    )
    page = await client.get("/admin/users")
    assert page.status_code == 200
    assert "Save Role" in page.text
    assert "onchange=" not in page.text
    assert test_user.role == "user"

    result = await client.post(f"/admin/users/{test_user.id}/set-role", data={"role": "moderator"})
    assert result.status_code == 303
    await db_session.refresh(test_user)
    assert test_user.role == "moderator"
