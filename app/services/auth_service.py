import uuid
from datetime import datetime, timezone
from typing import Optional

from sqlalchemy import select
from sqlalchemy.exc import IntegrityError
from sqlalchemy.ext.asyncio import AsyncSession

from app.models.user import User
from app.security import (
    create_access_token,
    create_refresh_token,
    decode_token,
    get_password_hash,
    verify_password,
)


async def register_user(db: AsyncSession, username: str, email: str, password: str) -> dict:
    existing = await db.execute(
        select(User).where((User.username == username) | (User.email == email))
    )
    if existing.first():
        raise ValueError("Имя пользователя или email уже заняты")
    user = User(
        id=uuid.uuid4(),
        username=username,
        email=email,
        display_name=username,
        password_hash=get_password_hash(password),
    )
    db.add(user)
    try:
        await db.commit()
    except IntegrityError:
        await db.rollback()
        raise ValueError("Имя пользователя или email уже заняты") from None
    await db.refresh(user)
    return _auth_response(user)


async def login_user(db: AsyncSession, username_or_email: str, password: str) -> dict:
    # Prefer the usual identifier for this input, with a fallback for older accounts.
    identifiers = (User.email, User.username) if "@" in username_or_email else (
        User.username, User.email
    )
    user = await db.scalar(select(User).where(identifiers[0] == username_or_email))
    if user is None:
        user = await db.scalar(select(User).where(identifiers[1] == username_or_email))
    if not user or not verify_password(password, user.password_hash):
        raise ValueError("Неверные учётные данные")
    if user.status != "active":
        raise ValueError("Аккаунт заблокирован")
    user.last_seen_at = datetime.now(timezone.utc)
    await db.commit()
    await db.refresh(user)
    return _auth_response(user)


async def refresh_token(db: AsyncSession, token: str) -> dict:
    payload = decode_token(token)
    if not payload or payload.get("type") != "refresh":
        raise ValueError("Недействительный токен обновления")
    user_id = payload.get("sub")
    if not user_id:
        raise ValueError("Неверный формат токена")
    try:
        user_uuid = uuid.UUID(user_id)
    except (TypeError, ValueError):
        raise ValueError("Неверный формат токена")
    result = await db.execute(select(User).where(User.id == user_uuid))
    user = result.scalar_one_or_none()
    if not user or user.status != "active":
        raise ValueError("Пользователь не найден или заблокирован")
    return _auth_response(user)


async def get_user_by_id(db: AsyncSession, user_id: uuid.UUID) -> Optional[User]:
    result = await db.execute(select(User).where(User.id == user_id))
    return result.scalar_one_or_none()


def _auth_response(user: User) -> dict:
    return {
        "access_token": create_access_token({"sub": str(user.id), "role": user.role}),
        "refresh_token": create_refresh_token({"sub": str(user.id)}),
        "token_type": "bearer",
        "user": {
            "id": str(user.id),
            "username": user.username,
            "display_name": user.display_name,
            "avatar_url": user.avatar_url,
        },
    }
