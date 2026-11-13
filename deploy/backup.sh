#!/usr/bin/env bash
# Dumps PostgreSQL and MongoDB into deploy/backups and keeps the last 14 days.
# Schedule daily with: crontab -e  ->  30 2 * * * /home/ubuntu/finora/deploy/backup.sh >> /home/ubuntu/finora/backup.log 2>&1
set -euo pipefail
cd "$(dirname "$0")"
set -a; . ./.env; set +a

mkdir -p backups
chmod 700 backups
stamp=$(date +%Y-%m-%d_%H%M)

docker compose exec -T postgres pg_dump -U finora -d finora --format=custom > "backups/postgres-$stamp.dump"
docker compose exec -T mongo mongodump --quiet --username finora --password "$MONGO_PASSWORD" \
  --authenticationDatabase admin --db finora --archive --gzip > "backups/mongo-$stamp.archive.gz"

find backups -type f -mtime +14 -delete
echo "$(date -Is) backup ok: $stamp"
