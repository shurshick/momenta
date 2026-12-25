# Momenta / Момент

Момент — социальное Android-приложение для живых ежедневных моментов: задание дня, камера, лента, реакции, комментарии и профиль.

> Один момент. Все вместе.

Текущая стабильная версия: **v0.5.2**.

## Приложение

| Момент дня | Мир сейчас |
|---|---|
| ![Момент дня](docs/screenshots/today.png) | ![Мир сейчас](docs/screenshots/feed.png) |

| Профиль | Настройки |
|---|---|
| ![Профиль](docs/screenshots/profile.png) | ![Настройки](docs/screenshots/settings.png) |

## Что уже есть

- Android-приложение на Kotlin + Jetpack Compose.
- FastAPI backend: auth, posts, feed, challenges, comments, reactions, reports.
- Админка для пользователей, постов, жалоб, настроек, аудита и версии сервера.
- Docker/TrueNAS deployment: API, worker, PostgreSQL, Redis, RustFS.
- APK и Docker image публикуются через GitHub Actions.
- Проверка обновлений Android идет через публичный backend endpoint `/api/v1/app/latest`.

## Android

Основные экраны:

- **Момент дня** — ежедневное задание и лучший момент дня.
- **Мир сейчас** — лента постов, лайки, комментарии, избранное, жалобы и удаление своих постов.
- **Создать** — камера, галерея, эффекты, предпросмотр и публикация.
- **Профиль** — аватар, статистика, свои и избранные моменты.
- **Настройки** — обновления, очередь публикаций, очистка кэша, аккаунт, диагностика и документы.

Сборка APK:

```bash
cd android
./gradlew assembleProdRelease
./gradlew verifyInstallableProdReleaseApk
```

Готовый APK лежит в релизах GitHub:
[Latest release](https://github.com/shurshick/momenta/releases/latest)

## Бренд

Канонический официальный знак с прозрачным фоном: [assets/brand/momenta-logo-official.png](assets/brand/momenta-logo-official.png).
Android использует его копию из `drawable-nodpi`; CI проверяет прозрачность и полное совпадение файлов.

## Backend

Для локальной разработки нужны Python 3.12+, uv, PostgreSQL, Redis и RustFS; для обработки видео — ffmpeg/ffprobe. Создайте `.env` по образцу `.env.example` и укажите адреса сервисов и свои секреты.

Установка зависимостей и запуск из корня репозитория:

```bash
uv sync --python 3.12 --extra dev
uv run alembic upgrade head
uv run uvicorn app.main:app --reload
```

Проверки (полный прогон с PostgreSQL, Redis и RustFS настроен в `.github/workflows/ci.yml`):

```bash
uv run python scripts/check_version_consistency.py
uv run ruff check .
uv run mypy app
uv run pytest -q
```

## Docker / TrueNAS

Production image:

```yaml
image: ghcr.io/shurshick/momenta:0.5.2
```

Документация по обновлению TrueNAS: [docs/DEPLOY_TRUENAS.md](docs/DEPLOY_TRUENAS.md)

## Обновления Android

Android больше не ходит напрямую в GitHub Releases API. Приложение проверяет:

```http
GET /api/v1/app/latest
```

Сервер отдает `version_name`, `version_code`, `apk_url`, `apk_sha256`, `mandatory` и release notes. Метаданные генерирует Android release workflow, сервер кеширует последний релиз с `android-update.json`.

## Релизы

- Release: [v0.5.2](https://github.com/shurshick/momenta/releases/tag/v0.5.2)
- Docker image: `ghcr.io/shurshick/momenta:0.5.2`
- Android APK: актуальная версия приложения `0.5.2`

## Документы

- Android: [android/README.md](android/README.md)
- Android architecture: [android/docs/ANDROID_ARCHITECTURE.md](android/docs/ANDROID_ARCHITECTURE.md)
- Android UI: [docs/ANDROID_UI.md](docs/ANDROID_UI.md)
- TrueNAS deploy: [docs/DEPLOY_TRUENAS.md](docs/DEPLOY_TRUENAS.md)
- API: [docs/API.md](docs/API.md)
- Privacy policy: [docs/PRIVACY_POLICY.md](docs/PRIVACY_POLICY.md)
- Terms of use: [docs/TERMS.md](docs/TERMS.md)
- Release style: [docs/RELEASE_STYLE.md](docs/RELEASE_STYLE.md)
- Changelog: [CHANGELOG.md](CHANGELOG.md)

