#!/usr/bin/env bash
# infra/bin/deploy.sh với aws, docker, curl giả và ROOT tạm: thứ tự các bước và các đường lỗi, không cần AWS.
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
logged() { grep -qF -- "$1" "$LOG"; }
not_logged() { ! logged "$1"; }
fails() { ! "$@" >/dev/null 2>&1; }
first_line() { grep -nF -- "$1" "$LOG" | head -1 | cut -d: -f1; }
before() {
  local a b
  a=$(first_line "$1")
  b=$(first_line "$2")
  [ -n "$a" ] && [ -n "$b" ] && [ "$a" -lt "$b" ]
}

# --- lệnh giả
bin=$work/bin
mkdir -p "$bin"
cat >"$bin/aws" <<'EOF'
#!/usr/bin/env bash
echo "aws $*" >>"$LOG"
case "$1 $2" in
  "ssm get-parameter") echo ex-staging-static ;;
  "ssm get-parameters-by-path") cat "$PARAMS" ;;
  "s3 cp")
    shift 2
    while [ "${1#--}" != "$1" ]; do shift 2; done
    cp "$FAKE_S3/${1#s3://ex-staging-static/}" "$2"
    ;;
esac
EOF
cat >"$bin/docker" <<'EOF'
#!/usr/bin/env bash
echo "docker $*" >>"$LOG"
case "$*" in
  *" up -d --remove-orphans"*) [ "${FAKE_UNHEALTHY:-0}" = 0 ] ;;
  *" pgbackrest --stanza=tms check"*) [ "${FAKE_BACKUP_BROKEN:-0}" = 0 ] ;;
  *" logs "*) echo sentinel-app-log ;;
esac
EOF
cat >"$bin/curl" <<'EOF'
#!/usr/bin/env bash
echo "curl $*" >>"$LOG"
echo '{"status":"UP"}'
EOF
cat >"$bin/systemctl" <<'EOF'
#!/usr/bin/env bash
echo "systemctl $*" >>"$LOG"
EOF
cat >"$bin/flock" <<'EOF'
#!/usr/bin/env bash
echo "flock $*" >>"$LOG"
[ "${FAKE_BACKUP_RUNNING:-0}" = 0 ]
EOF
chmod +x "$bin"/*

export PARAMS=$work/params
printf '/tms/staging/%s\t%s\n' \
  config/domain staging.tms.example.vn config/region ap-southeast-1 \
  config/ecr-registry 123456789012.dkr.ecr.ap-southeast-1.amazonaws.com \
  config/bucket-proofs ex-staging-proofs config/bucket-static ex-staging-static \
  config/bucket-backups ex-staging-backups config/java-xmx 512m config/pg-shared-buffers 256MB \
  config/redis-maxmemory 64mb config/db-url jdbc:postgresql://db:5432/tms \
  config/push-sender none config/mail-sender none config/tracking-provider none config/geocoding-provider none \
  db/postgres-password a db/owner-password b db/app-password c db/readonly-password d redis/password e >"$PARAMS"

# --- gói phát hành giả
export FAKE_S3=$work/s3
release() { # release <sha> <nội dung Caddyfile>
  local dir=$work/build-$1
  mkdir -p "$dir/web/admin" "$dir/web/driver" "$dir/bin" "$FAKE_S3/releases/$1"
  echo "admin $1" >"$dir/web/admin/index.html"
  echo "driver $1" >"$dir/web/driver/index.html"
  cp "$infra/compose.yaml" "$dir/"
  echo "$2" >"$dir/Caddyfile"
  cp "$infra"/bin/*.sh "$dir/bin/"
  cp -R "$infra/systemd" "$dir/systemd"
  printf 'APP_TAG=%s\nDB_IMAGE_TAG=18-3.6-def456\n' "$1" >"$dir/VERSION"
  tar -C "$dir" -czf "$FAKE_S3/releases/$1/release.tgz" .
  (cd "$FAKE_S3/releases/$1" && sha256sum release.tgz >release.sha256)
}
sha1=1111111111111111111111111111111111111111
sha2=2222222222222222222222222222222222222222
sha3=3333333333333333333333333333333333333333
release $sha1 caddy-one
release $sha2 caddy-one
release $sha3 caddy-two

export ROOT=$work/root
tms=$ROOT/opt/tms
mkdir -p "$ROOT"
deploy() {
  export LOG=$work/log
  : >"$LOG"
  PATH="$bin:$PATH" bash "$infra/bin/deploy.sh" "$@"
}

check "mã commit sai dạng bị từ chối" fails deploy staging v1.0.0
check "môi trường lạ bị từ chối" fails deploy dev $sha1
check "không làm gì khi tham số sai" not_logged "s3 cp"

check "triển khai lần đầu" deploy staging $sha1
check "tải gói theo mã commit" logged "s3://ex-staging-static/releases/$sha1/release.tgz"
check "sinh .env" grep -qxF "APP_TAG='$sha1'" "$tms/.env"
check "chép compose.yaml, Caddyfile" test -s "$tms/compose.yaml" -a -s "$tms/Caddyfile"
check "pull trước up" before " pull" "up -d --remove-orphans"
check "chờ khoẻ" logged "up -d --remove-orphans --wait"
check "tạo stanza sau khi lên" before "up -d --remove-orphans" "stanza-create"
check "kiểm sao lưu sau stanza-create" before "stanza-create" "pgbackrest --stanza=tms check"
check "pgBackRest chạy bằng người dùng postgres" logged "exec -T -u postgres db pgbackrest"
check "kiểm nhanh sau cùng" before "pgbackrest --stanza=tms check" "curl "
check "kiểm nhanh qua tên miền, trỏ về máy mình" logged "--resolve staging.tms.example.vn:443:127.0.0.1"
check "cài unit hẹn giờ sao lưu" test -s "$ROOT/etc/systemd/system/tms-backup-full.timer" -a -s "$ROOT/etc/systemd/system/tms-wal-age.service"
check "script sao lưu chạy được" test -x "$tms/bin/backup.sh" -a -x "$tms/bin/wal-age.sh"
check "cài đường báo sao lưu thất bại" test -x "$tms/bin/backup-failed.sh" -a -s "$ROOT/etc/systemd/system/tms-backup-failed.service"
check "nạp lại systemd rồi mới bật timer" before "systemctl daemon-reload" "systemctl enable --now"
check "bật cả ba timer" logged "systemctl enable --now tms-backup-full.timer tms-backup-diff.timer tms-wal-age.timer"
check "bật hẹn giờ sau khi đường sao lưu đã kiểm" before "pgbackrest --stanza=tms check" "systemctl enable --now"
check "chờ sao lưu đang chạy xong rồi mới đụng container" before "flock -w 600 9" "up -d --remove-orphans"
check "đưa web vào đúng chỗ" grep -qx "admin $sha1" "$tms/web/admin/index.html"
check "web tài xế" grep -qx "driver $sha1" "$tms/web/driver/index.html"
check "không đăng nhập docker bằng mật khẩu" not_logged "docker login"

check "triển khai bản mới" deploy staging $sha2
check "ghi tag trước đó" grep -qx $sha1 "$tms/.previous_tag"
check "web đổi sang bản mới" grep -qx "admin $sha2" "$tms/web/admin/index.html"
check "không còn thư mục tạm của web" test ! -e "$tms/web/admin.new" -a ! -e "$tms/web/admin.old"
check "Caddyfile không đổi thì không tạo lại caddy" not_logged "--force-recreate"

# lần đầu của bản đổi Caddyfile hỏng ở bước sao lưu: lần chạy lại vẫn phải tạo lại caddy
export FAKE_BACKUP_BROKEN=1
check "đường sao lưu hỏng thì dừng" fails deploy staging $sha3
check "chưa tạo lại caddy" not_logged "--force-recreate"
check "bản hỏng không thành bản chạy tốt" grep -qx $sha2 "$tms/.previous_tag"
export FAKE_BACKUP_BROKEN=0
check "triển khai Caddyfile mới" deploy staging $sha3
check "Caddyfile đổi thì tạo lại caddy" logged "up -d --no-deps --force-recreate caddy"
check "bản trước đó là bản chạy tốt gần nhất" grep -qx $sha2 "$tms/.previous_tag"
check "lần sau không tạo lại nữa" deploy staging $sha3
check "không còn dấu chờ tạo lại caddy" not_logged "--force-recreate"

echo broken >>"$FAKE_S3/releases/$sha1/release.tgz"
check "sai sha256 thì dừng" fails deploy staging $sha1
check "sai sha256 thì không đụng container" not_logged "docker "
check "sai sha256 thì giữ .env cũ" grep -qxF "APP_TAG='$sha3'" "$tms/.env"

export FAKE_BACKUP_RUNNING=1
check "sao lưu chạy quá lâu thì không triển khai" fails deploy staging $sha2
check "khi đó không đụng container" not_logged "up -d"
export FAKE_BACKUP_RUNNING=0
export FAKE_UNHEALTHY=1
out=$(deploy staging $sha2 2>&1) && status=0 || status=$?
check "không khoẻ thì dừng" test "$status" != 0
# kết quả đi ra GitHub Actions của một kho công khai: log ứng dụng chỉ nằm trên máy và CloudWatch
check "không in log ứng dụng ra ngoài" test -z "$(grep -F sentinel-app-log <<<"$out" || true)"
check "giữ log trên máy" grep -qF sentinel-app-log "$tms/last-failed-deploy.log"
check "chỉ chỗ xem log" grep -qF "/tms/staging/app" <<<"$out"
check "không khoẻ thì không đổi web" grep -qx "admin $sha3" "$tms/web/admin/index.html"

exit "$failed"
