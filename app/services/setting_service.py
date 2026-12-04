from sqlalchemy import func, select
from sqlalchemy.dialects.postgresql import insert as pg_insert
from sqlalchemy.dialects.sqlite import insert as sqlite_insert
from sqlalchemy.ext.asyncio import AsyncSession

from app.models.setting import Setting


async def get_setting(db: AsyncSession, key: str, default: str | None = None) -> str | None:
    value = await db.scalar(select(Setting.value).where(Setting.key == key))
    return value if value is not None else default


async def set_setting(db: AsyncSession, key: str, value: str) -> None:
    await set_settings(db, {key: value})


async def set_settings(db: AsyncSession, values: dict[str, str]) -> None:
    insert = sqlite_insert if db.get_bind().dialect.name == "sqlite" else pg_insert
    statement = insert(Setting).values(
        [{"key": key, "value": values[key]} for key in sorted(values)]
    )
    await db.execute(
        statement.on_conflict_do_update(
            index_elements=[Setting.key],
            set_={"value": statement.excluded.value, "updated_at": func.now()},
        )
    )
    await db.commit()


async def get_all_settings(db: AsyncSession) -> dict[str, str]:
    result = await db.execute(select(Setting.key, Setting.value))
    return {key: value for key, value in result}
