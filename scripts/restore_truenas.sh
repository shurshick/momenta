#!/usr/bin/env bash
# Restore to fresh storage and a separate empty PostgreSQL database.
set -Eeuo pipefail
umask 077
if [[ $# != 1 || "${MOMENTA_RESTORE_CONFIRM:-}" != "YES" ]]; then
  echo "Set MOMENTA_RESTORE_CONFIRM=YES and supply one backup directory" >&2
  exit 1
fi
DATA_ROOT=$(realpath -m "${MOMENTA_DATA_ROOT:?select a new recovery directory}")
case "$DATA_ROOT" in
  /mnt/*/momenta-restore-*) ;;
  *) exit 1 ;;
esac
[[ ! -e "$DATA_ROOT" && $(basename "$DATA_ROOT") == momenta-restore-* ]]
pg="${MOMENTA_POSTGRES_CONTAINER:?select a recovery container}"
[[ $(docker inspect -f '{{.Id}}' "$pg") != "$(docker inspect -f '{{.Id}}' momenta-postgres 2>/dev/null || true)" ]]
db="${MOMENTA_POSTGRES_DB:-momenta}"
user="${MOMENTA_POSTGRES_USER:-momenta}"
cd "$1"
sha256sum -c SHA256SUMS
for file in postgres.dump api.tar.gz manifest.txt; do
  grep -Fxq "$(sha256sum "$file")" SHA256SUMS
done
if [[ -f rustfs.tar ]]; then
  archive=rustfs.tar
  service=rustfs
else
  archive=minio.tar.gz
  service=minio
fi
grep -Fxq "$(sha256sum "$archive")" SHA256SUMS
[[ $(docker exec "$pg" psql -XAt -U "$user" -d "$db" -c "select count(*) from pg_tables where schemaname not in ('pg_catalog','information_schema')") == 0 ]]
mkdir "$DATA_ROOT"
mkdir "$DATA_ROOT/api" "$DATA_ROOT/$service"
tar --numeric-owner -xf "$archive" -C "$DATA_ROOT/$service"
tar --numeric-owner -xf api.tar.gz -C "$DATA_ROOT/api"
docker exec -i "$pg" pg_restore -U "$user" -d "$db" --no-owner --single-transaction <postgres.dump
echo "Recovered $service and API files under $DATA_ROOT and database $db in $pg"
