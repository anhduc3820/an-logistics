#!/usr/bin/env bash
# infra/compose.yaml hợp lệ và giữ đúng ràng buộc của tab 8, ADR-20. Cần Docker Compose, python3.
set -euo pipefail

tests=$(cd "$(dirname "$0")" && pwd)
infra=$(dirname "$tests")
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

# Bố cục như trên máy chủ: compose.yaml và .env nằm cạnh nhau trong /opt/tms.
cp "$infra/compose.yaml" "$infra/Caddyfile" "$work/"
cp "$infra/.env.server.example" "$work/.env"

docker compose --project-directory "$work" -f "$work/compose.yaml" config --format json >"$work/config.json"
python3 "$tests/compose_assert.py" "$work/config.json"
