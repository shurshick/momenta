#!/usr/bin/env bash
set -Eeuo pipefail
umask 077
root="${MOMENTA_BACKUP_ROOT:-/mnt/pool/backups/momenta}"
pg="${MOMENTA_POSTGRES_CONTAINER:-momenta-postgres}"
stamp=$(date -u +%Y%m%dT%H%M%SZ)
mkdir -p "$root"
exec 9>"$root/.backup.lock"
flock -n 9 || exit 1
work=$(mktemp -d "$root/.partial-XXXXXXXX")
mount_source() {
  docker inspect -f "{{range .Mounts}}{{if eq .Destination \"$2\"}}{{.Source}}{{end}}{{end}}" "$1"
}
media=$(mount_source momenta-rustfs /data)
api=$(mount_source momenta-api /app/data)
[[ -d "$media" && -d "$api" && "$media" != / && "$api" != / ]]
[[ $(docker exec momenta-api printenv S3_ENDPOINT) == http://rustfs:9000 ]]
for name in momenta-worker momenta-api momenta-rustfs; do
  [[ $(docker inspect -f '{{.State.Running}}' "$name") == true ]]
done
resume() {
  docker start momenta-rustfs >/dev/null || return 1
  for i in {1..45}; do
    if docker exec momenta-rustfs curl -fsS http://127.0.0.1:9000/health/ready >/dev/null 2>&1; then
      docker start momenta-api momenta-worker >/dev/null
      return
    fi
    sleep 1
  done
  echo "RustFS readiness timeout" >&2
  docker start momenta-api momenta-worker >/dev/null
  return 1
}
trap resume EXIT
docker stop momenta-worker momenta-api >/dev/null
docker exec "$pg" pg_dump -U "${MOMENTA_POSTGRES_USER:-momenta}" -d "${MOMENTA_POSTGRES_DB:-momenta}" -Fc --no-owner >"$work/postgres.dump"
docker exec -i "$pg" pg_restore -l <"$work/postgres.dump" >/dev/null
tar -C "$api" -czf "$work/api.tar.gz" .
docker stop momenta-rustfs >/dev/null
tar -C "$media" -cf "$work/rustfs.tar" .
resume
trap - EXIT
docker inspect -f '{{.Name}} {{.Config.Image}} {{.Image}}' "$pg" momenta-rustfs momenta-api >"$work/manifest.txt"
(cd "$work" && sha256sum postgres.dump rustfs.tar api.tar.gz manifest.txt >SHA256SUMS)
mv -T "$work" "$root/$stamp"
echo "Backup ready: $root/$stamp"
