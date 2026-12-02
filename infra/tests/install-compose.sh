#!/usr/bin/env bash
# CI: cài đúng bản Docker Compose mà máy chủ dùng (bootstrap.sh), kiểm sha256.
set -euo pipefail

version=v5.8.0
sha256=b8840f5008c447f41fce0a57ae3adeab42c89b1eb6e6012524bcabbfb4ffbaf6 # linux-x86_64
dir="$HOME/.docker/cli-plugins"

mkdir -p "$dir"
curl -fsSL -o "$dir/docker-compose" \
  "https://github.com/docker/compose/releases/download/$version/docker-compose-linux-x86_64"
echo "$sha256  $dir/docker-compose" | sha256sum -c -
chmod +x "$dir/docker-compose"
docker compose version
