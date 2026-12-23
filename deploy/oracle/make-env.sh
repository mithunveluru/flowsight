#!/usr/bin/env bash
# Writes .env with fresh secrets and the answers to four questions.
set -euo pipefail
cd "$(dirname "$0")"
if [ -f .env ]; then echo ".env already exists, leaving it alone"; exit 0; fi

read -rp "Backend address, without https (example: myapp.duckdns.org): " api
read -rp "Website address [https://flowsight-seven.vercel.app]: " site
read -rp "Brevo sender email: " sender
read -rsp "Brevo API key (hidden while you paste): " key; echo
site=${site:-https://flowsight-seven.vercel.app}

umask 077
cat > .env <<EOF
API_DOMAIN=$api
SITE_URL=${site%/}
BREVO_SENDER_EMAIL=$sender
BREVO_API_KEY=$key
POSTGRES_PASSWORD=$(openssl rand -hex 24)
JWT_SECRET=$(openssl rand -base64 48)
ML_SERVICE_TOKEN=$(openssl rand -hex 32)
# Upload address for nightly backups, ends with /o/ (see README.md, step 9)
BACKUP_UPLOAD_URL=
EOF
echo "Wrote .env"
