#!/usr/bin/env bash
# infra/bin/render-env.sh với aws giả: đủ khoá như .env.server.example, mật khẩu có ký tự đặc biệt không làm vỡ
# file, thiếu tham số thì không để lại file dở, không in bí mật. Có Docker thì kiểm cả cách compose đọc lại.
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
line() { grep -qxF -- "$1" "$work/env"; }

secret='p@ss $word #1 100%:x'
params() { # tên<TAB>giá trị, như --query 'Parameters[].[Name,Value]' --output text
  printf '/tms/staging/%s\t%s\n' \
    config/domain staging.tms.example.vn \
    config/region ap-southeast-1 \
    config/ecr-registry 123456789012.dkr.ecr.ap-southeast-1.amazonaws.com \
    config/bucket-proofs ex-staging-proofs \
    config/bucket-static ex-staging-static \
    config/bucket-backups ex-staging-backups \
    config/java-xmx 512m \
    config/pg-shared-buffers 256MB \
    config/redis-maxmemory 64mb \
    config/db-url jdbc:postgresql://db:5432/tms \
    db/postgres-password super-secret \
    db/owner-password owner-secret \
    db/app-password "$secret" \
    db/readonly-password readonly-secret \
    redis/password "$secret"
}
mkdir -p "$work/bin"
cat >"$work/bin/aws" <<'EOF'
#!/usr/bin/env bash
echo "aws $*" >>"$LOG"
cat "$PARAMS"
EOF
chmod +x "$work/bin/aws"
export LOG=$work/log PARAMS=$work/params
params >"$PARAMS"

render() {
  PATH="$work/bin:$PATH" TMS_ENV=staging APP_TAG=abc123 DB_IMAGE_TAG=18-3.6-def456 \
    bash "$infra/bin/render-env.sh" "$work/env"
}

output=$(render 2>&1) && status=0 || status=$?
check "chạy thành công" test "$status" = 0
check "đọc tham số kèm giải mã" grep -qF -- "--path /tms/staging/ --recursive --with-decryption" "$LOG"
check "không in bí mật" test -z "$(grep -F -e super-secret -e owner-secret -e "$secret" <<<"$output" || true)"
keys() { sed -n 's/^\([A-Z0-9_]*\)=.*/\1/p' "$1" | sort; }
check "đúng bộ khoá của .env.server.example" diff <(keys "$infra/.env.server.example") <(keys "$work/env")
check "giá trị được trích dẫn đơn" line "DB_APP_PASSWORD='$secret'"
check "DB_URL lấy từ tham số" line "DB_URL='jdbc:postgresql://db:5432/tms'"
check "REDIS_URL mã hoá phần trăm" line "REDIS_URL='redis://:p%40ss%20%24word%20%231%20100%25%3Ax@redis:6379'"
check "tag ảnh theo biến vào" line "APP_TAG='abc123'"
check "profile aws" line "SPRING_PROFILES_ACTIVE='aws'"
case $(uname -s) in
  Linux) check "quyền 0600" test "$(stat -c %a "$work/env")" = 600 ;;
esac

# mức C: tham số redis/url thay cho địa chỉ ghép từ mật khẩu
printf '/tms/staging/redis/url\trediss://:x@cache.internal:6379\n' >>"$PARAMS"
check "có redis/url thì dùng" render
check "REDIS_URL lấy từ tham số" line "REDIS_URL='rediss://:x@cache.internal:6379'"

# tham số tích hợp ngoài là tuỳ chọn (P20): không có thì không có dòng
params >"$PARAMS"
render >/dev/null 2>&1
check "chưa cấu hình Web Push thì không có dòng" fails grep -q '^TMS_PUSH_SENDER=' "$work/env"
printf '/tms/staging/%s\t%s\n' config/push-sender webpush push/vapid-public-key BKey >>"$PARAMS"
check "có tham số tuỳ chọn thì chạy" render
check "TMS_PUSH_SENDER lấy từ tham số" line "TMS_PUSH_SENDER='webpush'"
check "khoá VAPID công khai lấy từ tham số" line "TMS_VAPID_PUBLIC_KEY='BKey'"
check "chưa cấu hình email thì không có dòng" fails grep -q '^TMS_MAIL_SENDER=' "$work/env"
printf '/tms/staging/%s\t%s\n' config/mail-sender ses config/mail-from no-reply@example.test >>"$PARAMS"
check "có tham số email thì chạy" render
check "TMS_MAIL_SENDER lấy từ tham số" line "TMS_MAIL_SENDER='ses'"
check "TMS_MAIL_FROM lấy từ tham số" line "TMS_MAIL_FROM='no-reply@example.test'"
check "chưa cấu hình APNs thì không có dòng" fails grep -q '^TMS_APNS_' "$work/env"
printf '/tms/staging/%s\t%s\n' config/apns-enabled true push/apns-key-id K1 push/apns-team-id T1 push/apns-topic vn.test push/apns-private-key MIGTAgEA >>"$PARAMS"
check "có tham số APNs thì chạy" render
check "TMS_APNS_ENABLED lấy từ tham số" line "TMS_APNS_ENABLED='true'"
check "khoá APNs lấy từ tham số" line "TMS_APNS_PRIVATE_KEY='MIGTAgEA'"

rm -f "$work/env"
params | grep -v db/app-password >"$PARAMS"
check "thiếu tham số bắt buộc thì dừng" fails render
check "không để lại file dở" test ! -e "$work/env"

{
  params | grep -v db/app-password
  printf "/tms/staging/db/app-password\tit's-broken\n"
} >"$PARAMS"
check "mật khẩu chứa dấu nháy đơn bị từ chối" fails render
check "không để lại file dở khi từ chối" test ! -e "$work/env"

for broken in $'first-line\nsecond-line' $'ends-with-newline\n' $'ends-with-backslash\\'; do
  {
    params | grep -v db/app-password
    printf '/tms/staging/db/app-password\t%s\n' "$broken"
  } >"$PARAMS"
  message=$(render 2>&1) && status=0 || status=$?
  check "giá trị ${broken@Q} bị từ chối" test "$status" != 0
  check "báo đúng tham số" grep -qF -e db/app-password -e DB_APP_PASSWORD <<<"$message"
  check "không in giá trị" test -z "$(grep -F -e second-line -e ends-with <<<"$message" || true)"
done

if docker compose version >/dev/null 2>&1; then
  params >"$PARAMS"
  render >/dev/null
  cp "$infra/compose.yaml" "$infra/Caddyfile" "$work/"
  mv "$work/env" "$work/.env"
  read_back=$(docker compose --project-directory "$work" -f "$work/compose.yaml" --env-file "$work/.env" \
    config --format json | python3 -c '
import json, sys
env = json.load(sys.stdin)["services"]["app"]["environment"]
print(env["DB_APP_PASSWORD"].replace("$$", "$"))')
  check "compose đọc lại đúng mật khẩu" test "$read_back" = "$secret"
fi

exit "$failed"
