#!/usr/bin/env bash
# Dumps the database to backups/<weekday>.dump and uploads it when BACKUP_UPLOAD_URL is set.
# Weekday names overwrite last week's file, so deleted accounts are gone from backups in 7 days.
set -euo pipefail
cd "$(dirname "$0")"
umask 077
mkdir -p backups
name="$(date +%a).dump"

docker compose exec -T postgres pg_dump -U flowsight -Fc flowsight > "backups/$name.part"
# a dump that cannot be listed is not a backup
docker compose exec -T postgres pg_restore --list < "backups/$name.part" > /dev/null
mv "backups/$name.part" "backups/$name"

url=$(sed -n 's/^BACKUP_UPLOAD_URL=//p' .env)
if [ -n "$url" ]; then
  curl -fsS --retry 3 --max-time 600 -T "backups/$name" "$url$name"
  echo "$(date -Is) saved and uploaded $name"
else
  echo "$(date -Is) saved $name on this server only, BACKUP_UPLOAD_URL is empty"
fi
