# Deploy Momenta on TrueNAS SCALE

Короткая рабочая инструкция для тестового/предпродового разворачивания Momenta на TrueNAS SCALE через Custom App.

## 1. Требования

- TrueNAS SCALE 25.10.
- Включенный сервис **Apps**.
- Минимум 4 GB RAM и 20 GB свободного места на pool.
- Публичный Docker image `ghcr.io/shurshick/momenta`.

## 2. Dataset'ы

Создайте dataset'ы для постоянных данных:

| Dataset | Путь | Назначение |
|---|---|---|
| `momenta/postgres` | `/mnt/pool/app/momenta/postgres` | PostgreSQL данные |
| `momenta/redis` | `/mnt/pool/app/momenta/redis` | Redis AOF/RDB |
| `momenta/rustfs` | `/mnt/pool/app/momenta/rustfs` | RustFS объекты |
| `momenta/api` | `/mnt/pool/app/momenta/api` | API temp/logs |

Через shell:

```bash
zfs create pool/app/momenta
zfs create pool/app/momenta/postgres
zfs create pool/app/momenta/redis
zfs create pool/app/momenta/rustfs
zfs create pool/app/momenta/api
install -d -m 700 -o 10001 -g 10001 /mnt/pool/app/momenta/rustfs/{data,logs,queue}
install -d -m 700 -o 1000 -g 1000 /mnt/pool/app/momenta/rustfs/audit
install -d -m 700 /mnt/pool/app/momenta/rustfs/ops
```

Замените `pool` на имя вашего storage pool.

## 3. GitHub Container Registry

Образ хранится здесь:

```text
ghcr.io/shurshick/momenta
```

Для тестового стенда удобно использовать `latest`. Для production лучше фиксировать тег:

```yaml
image: ghcr.io/shurshick/momenta:0.5.2
```

Если TrueNAS не может скачать образ, сделайте package публичным:

1. GitHub → Profile → Packages → `momenta`.
2. Package settings.
3. Danger Zone → Change visibility → Public.

Альтернатива: добавить registry credentials в TrueNAS для `ghcr.io` с GitHub PAT и scope `read:packages`.

## 4. Custom App

В TrueNAS:

1. Apps → Discover Apps → Custom App.
2. Application name: `momenta`.
3. Выберите **Custom YAML**.
4. Вставьте YAML из [deploy/truenas/docker-compose.truenas.yml](../deploy/truenas/docker-compose.truenas.yml).

## 5. Обязательные замены

Перед запуском замените все `CHANGE_ME_*`.

| Переменная | Где используется | Рекомендация |
|---|---|---|
| `CHANGE_ME_DB_PASSWORD` | postgres, api, worker | 32+ символа |
| `CHANGE_ME_JWT_SECRET` | api | 64+ символа |
| `CHANGE_ME_ROOT_ACCESS`, `CHANGE_ME_ROOT_SECRET` | rustfs | Только администрирование |
| `CHANGE_ME_API_ACCESS`, `CHANGE_ME_API_SECRET` | api | Отдельная пара |
| `CHANGE_ME_WORKER_ACCESS`, `CHANGE_ME_WORKER_SECRET` | worker | Отдельная пара |
| `CHANGE_ME_AUDIT_TOKEN` | rustfs, rustfs-audit | Один токен в обоих местах, сохраните префикс Bearer у приёмника |
| `CHANGE_ME_ADMIN_PASSWORD` | api | 16+ символов |

Сгенерировать секреты можно так:

```bash
openssl rand -base64 48
```

## 6. Домены и прокси

Замените:

| Переменная | Пример |
|---|---|
| `PUBLIC_BASE_URL` | `https://momenta.example.com` |
| `CORS_ORIGINS` | `https://momenta.example.com` |
| `S3_PUBLIC_ENDPOINT` | `https://momenta-media.example.com` |

Для Nginx Proxy Manager:

API:

| Поле | Значение |
|---|---|
| Domain Names | `momenta.example.com` |
| Scheme | `http` |
| Forward Hostname / IP | TrueNAS IP |
| Forward Port | `8010` |

Media:

| Поле | Значение |
|---|---|
| Domain Names | `momenta-media.example.com` |
| Scheme | `http` |
| Forward Hostname / IP | TrueNAS IP |
| Forward Port | `9010` |

Включите SSL certificates для обоих доменов.

## 7. Запуск

Нажмите **Install**. TrueNAS должен поднять 6 контейнеров:

- `momenta-api`
- `momenta-worker`
- `momenta-postgres`
- `momenta-redis`
- `momenta-rustfs`
- `momenta-rustfs-audit`

При первой установке создайте бакет `momenta-media` и обе пары сервисных ключей через администрирование RustFS. До настройки ключей API может быть не готов. Дайте обоим сервисам ListBucket и GetBucketLocation на бакет, GetObject, PutObject и AbortMultipartUpload на `media/*`. DeleteObject нужен только API. Публично разрешите GetObject на `media/*`, запретите листинг. Проверьте /ready, загрузку и получение превью.

Шаблон рассчитан на новую установку. Для существующей сохраните реальные пути томов и ключи. Никогда не подключайте второй экземпляр RustFS к тому же каталогу данных.

Проверка:

```bash
curl -f http://TRUENAS_IP:8010/health
curl -f http://TRUENAS_IP:8010/ready
curl -f http://TRUENAS_IP:8010/api/v1/meta
```

Админка:

```text
http://TRUENAS_IP:8010/admin
```

Логин: `admin`
Пароль: значение `ADMIN_PASSWORD`.

## 8. Миграции

Начиная с `v0.2.70` контейнер API выполняет `alembic upgrade head` до запуска FastAPI. Это работает и для чистой установки, и для обновления существующей базы.

После запуска проверьте ревизию:

```bash
docker exec -it momenta-api alembic current
```

Ожидаемый результат: `008 (head)`.

Если API не стартовал из-за миграции, сначала смотрите его лог:

```bash
docker logs --tail 200 momenta-api
```

Ручной запуск остаётся аварийным вариантом:

```bash
docker exec -it momenta-api alembic upgrade head
```

Для `v0.2.52` добавлена миграция `005` с индексами и уникальностью жалоб/реакций:

- `posts(challenge_date, status, created_at DESC)`
- `posts(user_id, status, created_at DESC)`
- `posts(status, likes_count DESC, created_at DESC)`
- `posts(status, created_at DESC)`
- `comments(post_id, status, created_at)`
- `reports(post_id, status)`
- unique `reports(post_id, user_id)`
- unique `reactions(post_id, user_id, type)`

В `v0.2.50` добавлена новая настройка в уже существующую таблицу `settings`:

| Ключ | Значение по умолчанию | Описание |
|---|---:|---|
| `post_delete_window_minutes` | `60` | Сколько минут после публикации пользователь может удалить свой пост |

Если база уже поднята, setting создастся автоматически при старте API. Можно также выставить руками в админке: **Settings → Окно удаления своего поста, минут**.

## 8.1. Метаданные Android-обновления

Android-приложение проверяет обновления через backend:

```bash
curl -s http://TRUENAS_IP:8010/api/v1/app/latest
```

Backend сам берёт Android metadata из GitHub Release asset `android-update.json`.
Server-only релизы пропускаются, потому что в них этого asset нет.

Настройки у `momenta-api`:

```env
APP_MIN_SUPPORTED_ANDROID_VERSION_CODE=1
APP_LATEST_ANDROID_MANDATORY=false
APP_UPDATE_SOURCE=github
APP_UPDATE_GITHUB_REPO=shurshick/momenta
APP_UPDATE_METADATA_ASSET_NAME=android-update.json
APP_UPDATE_CACHE_TTL_SECONDS=300
```

`APP_VERSION` не используется для Android-обновлений. Версия сервера и версия APK теперь живут отдельно.

## 9. Обновление

Если используется `latest`:

1. Stop app в TrueNAS.
2. Pull/refresh image, если UI это позволяет.
3. Start app.

Если используется фиксированный тег:

1. Замените тег образа, например на `ghcr.io/shurshick/momenta:0.5.2`.
2. Запустите app заново.

После обновления проверьте:

```bash
curl -s http://TRUENAS_IP:8010/api/v1/meta
```

Версия в админке и `/api/v1/meta` берется из образа. Старый `APP_VERSION` в окружении больше не должен ломать отображение версии.

## 10. Backup и restore

Скрипт останавливает API, worker и на время архивации RustFS. Он определяет пути по подключённым томам и создаёт PostgreSQL custom dump, архивы RustFS/API и файл `SHA256SUMS`:

```bash
cd /path/to/momenta
sudo MOMENTA_BACKUP_ROOT=/mnt/pool/backups/momenta bash scripts/backup_truenas.sh
```

Перед restore обязательно остановите тестирование и укажите конкретный каталог backup. Restore сначала проверит SHA-256 и откажется работать без явного подтверждения:

```bash
cd /path/to/momenta
sudo MOMENTA_RESTORE_CONFIRM=YES \
  MOMENTA_DATA_ROOT=/mnt/pool/backups/momenta/momenta-restore-test \
  MOMENTA_POSTGRES_CONTAINER=momenta-test-db bash scripts/restore_truenas.sh \
  /mnt/pool/backups/momenta/20260715T120000Z
```

Заранее поднимите отдельный PostgreSQL с пустой базой momenta и пользователем momenta. Каталог восстановления должен быть новым. Поднимите восстановленный RustFS на той же версии из manifest.txt в изолированной сети с сохранёнными ключами. Конфигурацию, секреты и журнал аудита храните отдельно от архива. Проверьте ссылки из базы и хеши объектов. Перед откатом на MinIO перенесите изменения, накопившиеся после переключения.

Скопируйте scripts/monitor_truenas.py в rustfs/ops рядом с каталогом rustfs/audit. В TrueNAS Cron Jobs запускайте через /usr/bin/python3 от root каждые 5 минут. Результат в ops/monitor.json, ошибки в syslog. Проверяются /ready, RustFS, процесс worker, запрет листинга, доставка контрольного события в аудит и ошибки записи S3 за 6 минут.

Удалённые более 30 дней медиа сначала проверьте dry-run командой, затем удалите:

```bash
docker exec momenta-api python -m app.cli cleanup-media --dry-run --older-than-days 30
docker exec momenta-api python -m app.cli cleanup-media --older-than-days 30
```

## 11. Troubleshooting

### Образ не скачивается

Скорее всего, GHCR package приватный. Сделайте package публичным или добавьте registry credentials.

### Контейнеры не стартуют

Смотрите логи:

```bash
docker logs momenta-api
docker logs momenta-worker
docker logs momenta-postgres
docker logs momenta-redis
docker logs momenta-rustfs
```

### PostgreSQL не отвечает

Проверьте:

```bash
docker exec -it momenta-postgres pg_isready -U momenta -d momenta
```

### RustFS bucket не создан

Создайте бакет административным ключом RustFS и настройте политики из раздела 7.

### Медиа не грузятся

Проверьте:

- `S3_ENDPOINT` должен смотреть на `http://rustfs:9000`.
- `S3_PUBLIC_ENDPOINT` должен смотреть на публичный media-домен.
- Nginx Proxy Manager должен проксировать media-домен на порт `9010`.
- `WORKER_MEDIA_MAX_ATTEMPTS` задает число попыток обработки перед статусом `failed`.
- `WORKER_CONCURRENCY` задаёт число одновременно обрабатываемых постов.
- `WORKER_LEASE_SECONDS` задаёт срок аренды задачи, после которого зависший пост сможет подобрать другой worker.
- В админке `/admin/posts?status_filter=failed` можно увидеть ошибку и запустить retry.

### Rate limit мешает тестам

Настройки:

```env
RATE_LIMIT_LOGIN_PER_MINUTE=120
RATE_LIMIT_UPLOAD_PER_HOUR=100
```

После изменения окружения перезапустите app.

## 12. Порты

| Контейнер | Внутренний порт | Внешний порт | Доступ |
|---|---:|---:|---|
| momenta-api | 8000 | 8010 | HTTP API/admin |
| momenta-rustfs | 9000 | 9010 | S3/media |
| momenta-postgres | 5432 | нет | только внутри compose |
| momenta-redis | 6379 | нет | только внутри compose |

