#!/usr/bin/env bash
# Sao lưu pgBackRest, systemd gọi theo giờ (tab 8 § Sao lưu và khôi phục, ADR-26).
#   bash backup.sh full|diff
set -euo pipefail

type=${1:-}
case $type in
  full | diff) ;;
  *)
    echo "cách dùng: backup.sh full|diff" >&2
    exit 64
    ;;
esac

tms=${ROOT:-}/opt/tms # ROOT chỉ kiểm thử mới đặt
# pgBackRest phải chạy bằng postgres: chạy bằng root để lại file khoá làm archive-push hỏng
pg() {
  docker compose --progress quiet --project-directory "$tms" -f "$tms/compose.yaml" --env-file "$tms/.env" \
    exec -T -u postgres db "$@"
}

# hai lần chạy bù có thể đến cùng lúc khi máy vừa bật; chờ nhau thay vì lỗi vì khoá của pgBackRest
if command -v flock >/dev/null; then
  exec 9>"$tms/.backup.lock"
  flock 9
fi

# máy vừa bật thì cơ sở dữ liệu có thể chưa sẵn sàng
ready=
for _ in $(seq 1 60); do
  if pg pg_isready -q -h 127.0.0.1 -d tms; then
    ready=1
    break
  fi
  sleep "${WAIT_SECONDS:-5}"
done
if [ -z "$ready" ]; then
  echo "backup: cơ sở dữ liệu chưa sẵn sàng" >&2
  exit 1
fi

pg pgbackrest --stanza=tms stanza-create # chạy lại được
pg pgbackrest --stanza=tms --type="$type" backup
