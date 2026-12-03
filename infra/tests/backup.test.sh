#!/usr/bin/env bash
# backup.sh, backup-failed.sh, wal-age.sh và các timer (docker, aws giả): sao lưu đúng người dùng, đúng giờ,
# đẩy đúng số đo.
# shellcheck disable=SC2329,SC2016 # hàm gọi qua check; nội dung lệnh giả chỉ mở rộng khi nó chạy
set -euo pipefail

tests=$(cd "$(dirname "$0")" && pwd)
infra=$(dirname "$tests")
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
failed=0

check() {
  local what=$1
  shift
  if "$@"; then echo "ok   $what"; else
    echo "FAIL $what"
    failed=1
  fi
}
fails() { ! "$@" >/dev/null 2>&1; }
logged() { grep -qF -- "$1" "$LOG"; }
not_logged() { ! logged "$1"; }

bin=$work/bin
mkdir -p "$bin" "$work/root/opt/tms"
cat >"$bin/docker" <<'EOF'
#!/usr/bin/env bash
echo "docker $*" >>"$LOG"
case "$*" in
  *pg_isready*) [ "${FAKE_DOWN:-0}" = 0 ] ;;
  *" backup") [ "${FAKE_BROKEN:-0}" = 0 ] ;;
  *psql*) [ "${FAKE_BROKEN:-0}" = 0 ] && printf '%s\n' "${FAKE_AGE-42}" ;;
esac
EOF
cat >"$bin/aws" <<'EOF'
#!/usr/bin/env bash
echo "aws $*" >>"$LOG"
EOF
chmod +x "$bin"/*
printf "TMS_ENV='staging'\nAWS_REGION='ap-southeast-1'\n" >"$work/root/opt/tms/.env"
export PATH="$bin:$PATH" LOG=$work/log ROOT=$work/root WAIT_SECONDS=0

# --- backup.sh
backup() {
  : >"$LOG"
  bash "$infra/bin/backup.sh" "$@" >/dev/null 2>&1
}
for type in full diff; do
  check "sao lưu $type" backup $type
  check "sao lưu $type chạy bằng người dùng postgres" logged "exec -T -u postgres db pgbackrest --stanza=tms --type=$type backup"
done
check "tạo stanza trước khi sao lưu" test "$(grep -n 'stanza-create' "$LOG" | cut -d: -f1)" -lt "$(grep -n ' backup$' "$LOG" | cut -d: -f1)"
check "loại khác bị từ chối" fails backup incr
check "loại bị từ chối thì không đụng docker" not_logged "docker "
export FAKE_BROKEN=1
check "sao lưu hỏng thì mã thoát khác 0" fails backup full
export FAKE_BROKEN=0 FAKE_DOWN=1
check "cơ sở dữ liệu chưa sẵn sàng thì lỗi" fails backup full
check "chưa sẵn sàng thì không sao lưu" not_logged "pgbackrest"
export FAKE_DOWN=0

# --- wal-age.sh
age() {
  : >"$LOG"
  bash "$infra/bin/wal-age.sh" >/dev/null 2>&1
}
check "đẩy tuổi WAL" age
check "đúng namespace, tên, chiều và giá trị" logged \
  "cloudwatch put-metric-data --region ap-southeast-1 --namespace TMS/Backup --metric-name WalArchiveAgeSeconds --dimensions Env=staging --unit Seconds --value 42"
check "đọc từ pg_stat_archiver" logged "last_archived_time"
# không đẩy gì khi không biết: cảnh báo coi thiếu dữ liệu là vượt ngưỡng
export FAKE_AGE=
check "chưa đẩy được WAL nào thì lỗi" fails age
check "chưa đẩy được WAL nào thì không đẩy số đo" not_logged "put-metric-data"
export FAKE_AGE=42 FAKE_BROKEN=1
check "truy vấn lỗi thì lỗi" fails age
check "truy vấn lỗi thì không đẩy số đo" not_logged "put-metric-data"

# --- backup-failed.sh: systemd gọi khi sao lưu full hoặc diff thất bại
alert() {
  : >"$LOG"
  bash "$infra/bin/backup-failed.sh" >/dev/null 2>&1
}
check "đẩy số đo sao lưu thất bại" alert
check "sao lưu thất bại: đúng namespace, tên, chiều và giá trị" logged \
  "cloudwatch put-metric-data --region ap-southeast-1 --namespace TMS/Backup --metric-name BackupFailed --dimensions Env=staging --unit Count --value 1"
check "báo lỗi không cần cơ sở dữ liệu còn chạy" not_logged "docker "

# --- systemd
units=$infra/systemd
has() { grep -qxF -- "$2" "$units/$1"; }
check "full: chủ nhật 02:00 giờ Việt Nam" has tms-backup-full.timer "OnCalendar=Sun *-*-* 02:00:00 Asia/Ho_Chi_Minh"
check "diff: các ngày khác 02:00" has tms-backup-diff.timer "OnCalendar=Mon..Sat *-*-* 02:00:00 Asia/Ho_Chi_Minh"
for name in full diff; do
  check "$name: chạy bù khi máy đang tắt lúc đến giờ" has tms-backup-$name.timer "Persistent=true"
  check "$name: gọi đúng loại" has tms-backup-$name.service "ExecStart=/opt/tms/bin/backup.sh $name"
  check "$name: thất bại (kể cả quá giờ) thì báo" has tms-backup-$name.service "OnFailure=tms-backup-failed.service"
  # Requires= mà docker không lên thì job bị huỷ, không vào failed nên OnFailure= không chạy
  check "$name: docker hỏng thì vẫn chạy rồi lỗi" has tms-backup-$name.service "Wants=docker.service network-online.target"
  check "$name: không Requires=" fails grep -q "^Requires=" "$units/tms-backup-$name.service"
done
check "service báo lỗi gọi đúng script" has tms-backup-failed.service "ExecStart=/opt/tms/bin/backup-failed.sh"
check "gửi hỏng thì thử lại" has tms-backup-failed.service "Restart=on-failure"
check "thử lại sau 5 phút" has tms-backup-failed.service "RestartSec=5min"
check "tuổi WAL mỗi 5 phút" has tms-wal-age.timer "OnCalendar=*:0/5"
check "tuổi WAL gọi đúng script" has tms-wal-age.service "ExecStart=/opt/tms/bin/wal-age.sh"
for timer in "$units"/*.timer; do
  check "$(basename "$timer") bật được" grep -qxF "WantedBy=timers.target" "$timer"
  check "$(basename "$timer") có service cùng tên" test -f "${timer%.timer}.service"
done

exit "$failed"
