#!/usr/bin/env bash
# Ảnh tms-app chạy thật với ảnh tms-postgres, Redis và RustFS (S3): profile aws, Flyway bằng tms_owner,
# /actuator/health UP, tài xế tải được ảnh lên bucket. Cấu hình là file do render-env.sh sinh, đúng như máy chủ
# (ENG-002); chỉ thêm địa chỉ và khoá của S3 giả cùng cookie cho HTTP. Đừng đặt thêm biến nào khác ở đây: đặt tay
# chế độ lưu tệp hay tên bucket sẽ che lỗi cấu hình của máy chủ.
# Build cho kiến trúc của máy chạy (nhanh); ARM64 kiểm riêng ở bước build ảnh. Cần Docker và JAR đã đóng gói.
# shellcheck disable=SC2329 # cleanup gọi qua trap
set -euo pipefail

tests=$(cd "$(dirname "$0")" && pwd)
repo=$(dirname "$(dirname "$tests")")
id=tms-smoke-$$
redis_image=$(sed -n 's/^    image: \(redis:[^ ]*\).*/\1/p' "$repo/infra/compose.yaml")
s3_image=$(sed -n 's/^    image: \(rustfs[^ ]*\).*/\1/p' "$repo/infra/compose.local.yaml")
aws_image=$(sed -n 's/^    image: \(amazon\/aws-cli[^ ]*\).*/\1/p' "$repo/infra/compose.local.yaml")
work=$(mktemp -d)

cleanup() {
  local status=$?
  if [ "$status" != 0 ]; then
    docker logs "$id-db" 2>&1 | tail -30 || true
    docker logs "$id-app" 2>&1 | tail -60 || true
  fi
  rm -rf "$work"
  docker rm -f -v "$id-app" "$id-db" "$id-redis" "$id-s3" >/dev/null 2>&1 || true
  docker network rm "$id" >/dev/null 2>&1 || true
}
trap cleanup EXIT

docker build -q -t tms-postgres:smoke "$repo/infra/postgres" >/dev/null
docker build -q -t tms-app:smoke "$repo/backend" >/dev/null

# file .env của máy chủ, sinh từ tham số mẫu (aws giả)
mkdir "$work/bin"
# shellcheck disable=SC2016 # lệnh giả tự mở rộng khi chạy
printf '#!/usr/bin/env bash\ncat "$PARAMS"\n' >"$work/bin/aws"
chmod +x "$work/bin/aws"
PATH="$work/bin:$PATH" PARAMS="$tests/fixtures/ssm-params.tsv" TMS_ENV=staging APP_TAG=smoke DB_IMAGE_TAG=smoke \
  bash "$repo/infra/bin/render-env.sh" "$work/env.quoted"
# compose bỏ cặp nháy đơn bao giá trị, docker run --env-file thì giữ nguyên
sed "s/^\([A-Z0-9_]*\)='\(.*\)'\$/\1=\2/" "$work/env.quoted" >"$work/env"
value() { sed -n "s/^$1=//p" "$work/env"; }
bucket=$(value S3_BUCKET_PROOFS)
redis_password=$(value REDIS_PASSWORD)

docker network create "$id" >/dev/null
docker run -d --name "$id-db" --network "$id" --network-alias db \
  -e POSTGRES_PASSWORD="$(value POSTGRES_PASSWORD)" -e TMS_OWNER_PASSWORD="$(value DB_OWNER_PASSWORD)" \
  -e TMS_APP_PASSWORD="$(value DB_APP_PASSWORD)" -e TMS_READONLY_PASSWORD="$(value TMS_READONLY_PASSWORD)" \
  tms-postgres:smoke >/dev/null
docker run -d --name "$id-redis" --network "$id" --network-alias redis "$redis_image" \
  redis-server --requirepass "$redis_password" --save "" --appendonly no >/dev/null
docker run -d --name "$id-s3" --network "$id" --network-alias s3 -p 127.0.0.1::9000 \
  -e RUSTFS_ACCESS_KEY=ci-access -e RUSTFS_SECRET_KEY=ci-s3-secret "$s3_image" >/dev/null

# us-east-1: RustFS không tạo bucket khi CLI gửi kèm vùng khác (infra/compose.local.yaml)
s3api() {
  docker run --rm --network "$id" -e AWS_ACCESS_KEY_ID=ci-access -e AWS_SECRET_ACCESS_KEY=ci-s3-secret \
    -e AWS_DEFAULT_REGION=us-east-1 "$aws_image" --endpoint-url http://s3:9000 s3api "$@"
}
for attempt in $(seq 1 15); do
  if s3api create-bucket --bucket "$bucket" >"$work/bucket.log" 2>&1; then break; fi
  if [ "$attempt" = 15 ]; then
    cat "$work/bucket.log"
    echo "FAIL không tạo được bucket thử"
    exit 1
  fi
  sleep 2
done

for _ in $(seq 1 60); do
  if docker exec "$id-db" pg_isready -h 127.0.0.1 -U postgres -d tms >/dev/null 2>&1; then break; fi
  sleep 1
done

# phần environment của compose.yaml, rồi các biến riêng của bài thử
docker run -d --name "$id-app" --network "$id" -p 127.0.0.1::8080 --env-file "$work/env" \
  -e JAVA_TOOL_OPTIONS="-Xmx$(value JAVA_XMX) -XX:+UseCompactObjectHeaders -XX:+ExitOnOutOfMemoryError" \
  -e TMS_PUBLIC_URL="https://$(value TMS_DOMAIN)" -e POSTGRES_PASSWORD= -e TMS_READONLY_PASSWORD= \
  -e TMS_S3_ENDPOINT=http://s3:9000 -e AWS_ACCESS_KEY_ID=ci-access -e AWS_SECRET_ACCESS_KEY=ci-s3-secret \
  -e TMS_COOKIE_SECURE=false \
  tms-app:smoke >/dev/null
base="http://127.0.0.1:$(docker port "$id-app" 8080/tcp | head -1 | sed 's/.*://')"

# health không tính Redis (tab 8), nên kiểm riêng: ứng dụng đã đăng ký kênh quyền đúng môi trường
subscribed() {
  local count
  for _ in $(seq 1 30); do
    count=$(docker exec "$id-redis" redis-cli -a "$redis_password" --no-auth-warning \
      pubsub numsub tms:staging:authz:policy-changed | tail -1)
    if [ "$count" -ge 1 ]; then return 0; fi
    sleep 1
  done
  return 1
}

# Dữ liệu demo rồi smoke.sh thật: xuất file, tài xế tải ảnh. Ảnh phải nằm trong bucket của file cấu hình.
check_storage() {
  local cookies=$work/cookies status company s3_port
  docker cp "$repo/ops/seed" "$id-db:/tmp/seed" >/dev/null
  docker exec -e TMS_ENV=staging -e PGHOST=127.0.0.1 -e PGDATABASE=tms -e PGUSER=tms_app \
    -e PGPASSWORD="$(value DB_APP_PASSWORD)" "$id-db" bash /tmp/seed/run.sh >/dev/null
  curl -fsS -o /dev/null -c "$cookies" -H 'Content-Type: application/json' "$base/api/v1/auth/login" \
    -d '{"phone":"+84900000005","password":"AnLog!2026#Demo","client":"DRIVER_PWA"}'
  # seed ghi thẳng casbin_rule; ứng dụng nạp lại chính sách sau tối đa 60 s (ADR-21), trước đó trả 403.
  # Không chờ bằng /me được: /me đọc quyền từ cơ sở dữ liệu, không qua enforcer.
  for _ in $(seq 1 45); do
    status=$(curl -sS -o /dev/null -w '%{http_code}' -b "$cookies" "$base/api/v1/driver/trips")
    if [ "$status" != 403 ]; then break; fi
    sleep 2
  done
  echo "     chính sách quyền sau seed: HTTP $status"

  # địa chỉ ký sẵn dùng tên máy s3 của mạng Docker: chỉ cho curl nơi kết nối, chữ ký giữ nguyên
  s3_port=$(docker port "$id-s3" 9000/tcp | head -1 | sed 's/.*://')
  echo "connect-to = \"s3:9000:127.0.0.1:$s3_port\"" >"$work/.curlrc"
  CURL_HOME=$work SMOKE_PHONE=+84900000001 SMOKE_PASSWORD='AnLog!2026#Demo' \
    SMOKE_DRIVER_PHONE=+84900000005 SMOKE_DRIVER_PASSWORD='AnLog!2026#Demo' \
    bash "$repo/infra/bin/smoke.sh" "$base"
  company=$(curl -fsS -b "$cookies" "$base/api/v1/me" |
    python3 -c 'import json, sys; print(json.load(sys.stdin)["companyId"])')
  s3api head-object --bucket "$bucket" \
    --key "proofs/$company/2020/01/00000000-0000-7000-8000-000000000001.jpg" >/dev/null
}

for _ in $(seq 1 90); do
  # curl chạy trong container, đúng như healthcheck của compose.yaml
  if docker exec "$id-app" curl -fs http://localhost:8080/actuator/health >/dev/null 2>&1; then
    echo "ok   healthcheck trong container UP"
    curl -fs "$base/actuator/health"
    echo
    if curl -fs -o /dev/null "$base/actuator/env"; then
      echo "FAIL /actuator/env không được trả lời"
      exit 1
    fi
    echo "ok   /actuator/env bị từ chối"
    if ! subscribed; then
      echo "FAIL ứng dụng chưa đăng ký kênh Redis"
      exit 1
    fi
    echo "ok   đã nối Redis"
    check_storage # gọi trần để set -e dừng ở đúng lệnh hỏng
    echo "ok   ảnh của tài xế nằm trong bucket $bucket"
    exit 0
  fi
  if [ "$(docker inspect -f '{{.State.Running}}' "$id-app")" != true ]; then break; fi
  sleep 2
done

echo "FAIL ứng dụng không khoẻ"
exit 1
