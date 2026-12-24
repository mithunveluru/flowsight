#!/usr/bin/env bash
# Replaces the database with a dump file: ./restore.sh neon.dump
set -euo pipefail
file=$(realpath "${1:?usage: ./restore.sh file.dump}")
cd "$(dirname "$0")"

docker compose up -d --wait postgres
docker compose exec -T postgres pg_restore --list < "$file" > /dev/null
read -rp "This replaces everything in the server's database. Type yes to go on: " ok
[ "$ok" = yes ] || exit 1

docker compose stop backend
umask 077
mkdir -p backups
safety="backups/before-restore-$(date +%F-%H%M%S).dump"
docker compose exec -T postgres pg_dump -U flowsight -Fc flowsight > "$safety"
echo "Saved the current database to $safety. Delete it once the restore looks right."
docker compose exec -T postgres dropdb -U flowsight --if-exists --force flowsight
docker compose exec -T postgres createdb -U flowsight flowsight
docker compose exec -T postgres pg_restore -U flowsight -d flowsight --no-owner --no-acl --exit-on-error < "$file"
docker compose exec -T postgres psql -U flowsight -tAc "select 'users: ' || count(*) from users"
echo "Restored. Start the backend with: docker compose up -d"
