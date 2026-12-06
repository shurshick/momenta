import uuid
from datetime import date, timedelta

import pytest
from sqlalchemy import select

from app.models.challenge import Challenge
from app.models.post import Post
from app.services.challenge_service import (
    current_app_date,
    generate_auto_challenge_for_date,
    get_or_create_today_challenge,
)
from app.services.challenge_templates import AUTO_CHALLENGE_TEMPLATES


@pytest.mark.asyncio
async def test_get_today_challenge_returns_existing(client, auth_headers, test_challenge):
    response = await client.get("/api/v1/challenges/today", headers=auth_headers)

    assert response.status_code == 200
    data = response.json()
    assert data["id"] == str(test_challenge.id)
    assert data["title"] == "Тестовый челлендж"
    assert data["source"] == "manual"


@pytest.mark.asyncio
async def test_get_today_challenge_is_public(client, test_challenge):
    response = await client.get("/api/v1/challenges/today")

    assert response.status_code == 200
    data = response.json()
    assert data["id"] == str(test_challenge.id)
    assert data["title"] == "Тестовый челлендж"
    assert data["user_posted"] is False


@pytest.mark.asyncio
async def test_get_today_challenge_ignores_invalid_auth(client, test_challenge):
    response = await client.get(
        "/api/v1/challenges/today",
        headers={"Authorization": "Bearer invalid-token"},
    )

    assert response.status_code == 200
    assert response.json()["id"] == str(test_challenge.id)


@pytest.mark.asyncio
async def test_get_today_challenge_auto_creates_when_missing(client, auth_headers, db_session):
    response = await client.get("/api/v1/challenges/today", headers=auth_headers)

    assert response.status_code == 200
    data = response.json()
    assert data["title"]
    assert data["description"]
    assert data["prompt"]
    assert data["source"] == "auto"

    result = await db_session.execute(
        select(Challenge).where(Challenge.challenge_date == current_app_date())
    )
    assert result.scalar_one_or_none() is not None


@pytest.mark.asyncio
async def test_get_today_challenge_is_idempotent(client, auth_headers, db_session):
    first = await client.get("/api/v1/challenges/today", headers=auth_headers)
    second = await client.get("/api/v1/challenges/today", headers=auth_headers)

    assert first.status_code == 200
    assert second.status_code == 200
    assert first.json()["id"] == second.json()["id"]

    result = await db_session.execute(
        select(Challenge).where(Challenge.challenge_date == current_app_date())
    )
    assert len(result.scalars().all()) == 1


@pytest.mark.asyncio
async def test_get_today_challenge_unique_per_date(db_session):
    first = await get_or_create_today_challenge(db_session, date.today())
    second = await get_or_create_today_challenge(db_session, date.today())

    assert first.id == second.id


@pytest.mark.asyncio
async def test_auto_generated_challenge_has_title_description_prompt(db_session):
    challenge = await generate_auto_challenge_for_date(db_session, date.today())

    assert challenge.title_ru
    assert challenge.description_ru
    assert challenge.prompt_ru
    assert challenge.source == "auto"
    assert challenge.status == "active"


@pytest.mark.asyncio
async def test_manual_challenge_has_priority_if_exists(client, auth_headers, test_challenge):
    response = await client.get("/api/v1/challenges/today", headers=auth_headers)

    assert response.status_code == 200
    assert response.json()["id"] == str(test_challenge.id)
    assert response.json()["source"] == "manual"


@pytest.mark.asyncio
async def test_daily_challenges_vary_and_do_not_repeat_within_31_days(db_session):
    categories = {template.title: template.category for template in AUTO_CHALLENGE_TEMPLATES}
    assert len(categories) == len(AUTO_CHALLENGE_TEMPLATES) >= 31
    assert len({template.prompt for template in AUTO_CHALLENGE_TEMPLATES}) == len(categories)

    start = date(2027, 1, 1)
    titles = []
    for day in range(75):
        challenge_date = start + timedelta(days=day)
        challenge = await get_or_create_today_challenge(db_session, challenge_date)
        title = challenge.title_ru
        assert challenge.challenge_date == challenge_date
        assert title in categories
        assert title not in titles[-30:]
        if titles:
            assert categories[title] != categories[titles[-1]]
        titles.append(title)


@pytest.mark.asyncio
async def test_get_today_challenge_handles_unique_conflict_without_500(client, auth_headers):
    first = await client.get("/api/v1/challenges/today", headers=auth_headers)
    second = await client.get("/api/v1/challenges/today", headers=auth_headers)

    assert first.status_code == 200
    assert second.status_code == 200
    assert first.json()["id"] == second.json()["id"]


@pytest.mark.asyncio
async def test_get_challenge_by_date(client, test_challenge):
    response = await client.get(f"/api/v1/challenges/by-date/{current_app_date().isoformat()}")

    assert response.status_code == 200
    data = response.json()
    assert data["id"] == str(test_challenge.id)
    assert data["source"] == "manual"


@pytest.mark.asyncio
async def test_today_participants_count_ignores_deleted_posts(
    client,
    auth_headers,
    test_user,
    test_challenge,
    db_session,
):
    db_session.add_all(
        [
            Post(
                id=uuid.uuid4(),
                user_id=test_user.id,
                challenge_id=test_challenge.id,
                challenge_date=current_app_date(),
                media_type="photo",
                original_url="https://example.com/active.jpg",
                status="active",
            ),
            Post(
                id=uuid.uuid4(),
                user_id=test_user.id,
                challenge_id=test_challenge.id,
                challenge_date=current_app_date(),
                media_type="photo",
                original_url="https://example.com/deleted.jpg",
                status="deleted",
            ),
        ]
    )
    await db_session.commit()

    response = await client.get("/api/v1/challenges/today", headers=auth_headers)

    assert response.status_code == 200
    assert response.json()["participants_count"] == 1


@pytest.mark.asyncio
async def test_get_today_challenge_handles_multiple_user_posts(
    client,
    auth_headers,
    test_user,
    test_challenge,
    db_session,
):
    db_session.add_all(
        [
            Post(
                id=uuid.uuid4(),
                user_id=test_user.id,
                challenge_id=test_challenge.id,
                challenge_date=current_app_date(),
                media_type="photo",
                original_url="https://example.com/active.jpg",
                status="active",
            ),
            Post(
                id=uuid.uuid4(),
                user_id=test_user.id,
                challenge_id=test_challenge.id,
                challenge_date=current_app_date(),
                media_type="photo",
                original_url="https://example.com/processing.jpg",
                status="processing",
            ),
        ]
    )
    await db_session.commit()

    response = await client.get("/api/v1/challenges/today", headers=auth_headers)

    assert response.status_code == 200
    assert response.json()["user_posted"] is True
