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

# máy khôi phục thử: không đẩy WAL vào kho thật, không cần quyền ghi CloudWatch Logs
docker compose --project-directory "$work" -f "$work/compose.yaml" -f "$infra/../ops/restore-check/compose.override.yaml" \
  config --format json >"$work/restore.json"
python3 - "$work/restore.json" <<'EOF'
import json, sys
db = json.load(open(sys.argv[1]))["services"]["db"]
assert db["logging"] == {"driver": "json-file"}, db["logging"]
command = " ".join(db["command"])
assert "archive_mode=off" in command and "archive_mode=on" not in command, command
assert "archive_command" not in command, command
print("ok   chồng cấu hình khôi phục thử")
EOF
