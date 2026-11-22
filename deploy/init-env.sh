#!/usr/bin/env bash
# Creates deploy/.env with new random passwords and keys. Run once per server.
set -euo pipefail
cd "$(dirname "$0")"

if [ $# -ne 1 ]; then
  echo "Usage: ./init-env.sh <domain>   e.g. ./init-env.sh api.finora.in  or  ./init-env.sh 152-67-1-2.sslip.io" >&2
  exit 1
fi
if [ -e .env ]; then
  echo ".env already exists. Replacing MARK1_PII_KEY would make every stored PAN unreadable, so it is not overwritten." >&2
  exit 1
fi

umask 077
cat > .env <<EOF
DOMAIN=$1
POSTGRES_PASSWORD=$(openssl rand -hex 24)
MONGO_PASSWORD=$(openssl rand -hex 24)
MARK1_JWT_SECRET=$(openssl rand -base64 48 | tr -d '\n')
MARK1_PII_KEY=$(openssl rand -base64 32 | tr -d '\n')
MARK1_ADMIN_TOKEN_ID=$(cat /proc/sys/kernel/random/uuid)
# SMTP for password reset codes, e.g. smtp.gmail.com with an app password:
SMTP_HOST=
SMTP_USERNAME=
SMTP_PASSWORD=
MAIL_FROM=
EOF

echo "Wrote deploy/.env. Copy it somewhere safe off this server (a password manager):"
echo "without MARK1_PII_KEY the PANs in the database and its backups cannot be decrypted."
