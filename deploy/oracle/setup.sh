#!/usr/bin/env bash
# Prepares a fresh Ubuntu server: Docker, 2 GB of swap for builds, and .env with new secrets.
# Safe to run again: it never overwrites an existing .env.
set -euo pipefail
cd "$(dirname "$0")"

sudo apt-get update -q
sudo apt-get install -y -q docker.io docker-compose-v2 docker-buildx
sudo usermod -aG docker "$USER"

if [ ! -f /swapfile ]; then
  sudo fallocate -l 2G /swapfile
  sudo chmod 600 /swapfile
  sudo mkswap /swapfile
  sudo swapon /swapfile
  echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab >/dev/null
fi

./make-env.sh
echo "Done. Log out and back in once, so Docker works without sudo."
