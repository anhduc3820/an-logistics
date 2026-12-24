#!/usr/bin/env bash
# Dựng stack thật cho Playwright trên CI (P17-T05, tab 9 § 10 luồng đầu cuối):
#   - PostGIS, Redis, RustFS (S3) từ infra/compose.local.yaml;
#   - ứng dụng chạy bằng JAR trên máy runner, profile local (Flyway, S3 = RustFS, vị trí giả lập);
#   - ops/seed/run.sh nạp dữ liệu demo;
#   - Caddy với infra/Caddyfile thật phục vụ apps/admin ở "/", apps/driver ở "/driver/" và chuyển /api/* sang ứng dụng.
# Ứng dụng và RustFS cùng ở localhost nên URL ký sẵn của S3 dùng được cả trong ứng dụng lẫn trình duyệt.
# Cần Docker, Java 25, psql, JAR đã đóng gói (backend/target) và hai SPA đã build (frontend/apps/*/dist).
#
#   bash infra/ci/e2e-stack.sh up     dựng và nạp dữ liệu, in địa chỉ
#   bash infra/ci/e2e-stack.sh check  sau Playwright: dữ liệu các luồng để lại không được lệch (ENG-111)
#   bash infra/ci/e2e-stack.sh logs   chép nhật ký vào $E2E_LOG_DIR (mặc định e2e-logs)
#   bash infra/ci/e2e-stack.sh down   dừng hết
set -euo pipefail

repo=$(cd "$(dirname "$0")/../.." && pwd)
work=${RUNNER_TEMP:-/tmp}/tms-e2e
logs=${E2E_LOG_DIR:-$repo/e2e-logs}
site_port=8088
caddy=tms-e2e-caddy

# Mật khẩu chỉ dùng trong runner CI, không phải bí mật.
export POSTGRES_PASSWORD=e2e-superuser TMS_OWNER_PASSWORD=e2e-owner TMS_APP_PASSWORD=e2e-app
export TMS_READONLY_PASSWORD=e2e-readonly REDIS_PASSWORD=e2e-redis
export S3_ACCESS_KEY=tmse2e S3_SECRET_KEY=e2e-s3-secret

compose() { docker compose -f "$repo/infra/compose.local.yaml" "$@"; }

wait_for() { # wait_for "mô tả" số-giây lệnh…
  local what=$1 tries=$2
  shift 2
  for _ in $(seq 1 "$tries"); do
    if "$@" >/dev/null 2>&1; then
      echo "ok   $what"
      return 0
    fi
    sleep 1
  done
  echo "FAIL $what"
  return 1
}

admin_has_permissions() {
  local jar=$work/admin.cookies
  rm -f "$jar"
  curl -fs -c "$jar" -H 'Content-Type: application/json' \
    -d '{"phone":"+84900000001","password":"AnLog!2026#Demo","client":"WEB"}' \
    http://localhost:8080/api/v1/auth/login >/dev/null &&
    curl -fs -b "$jar" http://localhost:8080/api/v1/me | grep -q '"order.read"'
}

up() {
  mkdir -p "$work" "$logs"
  compose up -d db redis s3
  compose run --rm s3-init   # tạo bucket rồi thoát
  # Trình duyệt PUT ảnh thẳng lên S3 bằng URL ký sẵn nên bucket cần CORS, như aws_s3_bucket_cors_configuration ở
  # infra/terraform/modules/tms-env/s3.tf (nguồn là địa chỉ Caddy của stack này).
  local bucket cors
  # s3-init giấu lỗi tạo bucket (2>/dev/null); ở đây kiểm lại và tạo lần nữa, hiện lỗi nếu có.
  for bucket in tms-local-proofs tms-local-static tms-local-documents; do
    if ! compose run --rm -T --entrypoint aws s3-init --endpoint-url http://s3:9000 \
      s3api head-bucket --bucket "$bucket" >/dev/null 2>&1; then
      echo "bucket $bucket chưa có, tạo lại"
      compose run --rm -T -e AWS_DEFAULT_REGION=us-east-1 --entrypoint aws s3-init \
        --endpoint-url http://s3:9000 s3api create-bucket --bucket "$bucket"
    fi
  done
  cors='{"CORSRules":[{"AllowedOrigins":["http://localhost:'$site_port'"],"AllowedMethods":["GET","PUT"],"AllowedHeaders":["*"],"ExposeHeaders":["ETag"],"MaxAgeSeconds":3000}]}'
  for bucket in tms-local-proofs tms-local-documents; do
    compose run --rm --entrypoint aws s3-init --endpoint-url http://s3:9000 \
      s3api put-bucket-cors --bucket "$bucket" --cors-configuration "$cors" ||
      echo "::warning::RustFS không nhận CORS cho $bucket"
  done
  wait_for "PostgreSQL sẵn sàng" 90 compose exec -T db pg_isready -U postgres -d tms

  local jar
  jar=$(find "$repo/backend/target" -maxdepth 1 -name 'tms-*.jar' ! -name '*-plain.jar' | head -1)
  [ -n "$jar" ] || { echo "FAIL chưa có JAR, chạy ./mvnw -B package -DskipTests trước"; return 1; }

  # Cùng tên biến với infra/.env.example; thêm các khoá chỉ CI cần.
  (
    export SPRING_PROFILES_ACTIVE=local TMS_ENV=local
    export DB_URL=jdbc:postgresql://localhost:5432/tms
    export DB_APP_USER=tms_app DB_APP_PASSWORD=$TMS_APP_PASSWORD
    export DB_OWNER_USER=tms_owner DB_OWNER_PASSWORD=$TMS_OWNER_PASSWORD
    export REDIS_URL=redis://:$REDIS_PASSWORD@localhost:6379
    export TMS_STORAGE_MODE=s3 S3_ENDPOINT=http://localhost:9000 S3_REGION=ap-southeast-1
    export S3_BUCKET_PROOFS=tms-local-proofs S3_BUCKET_STATIC=tms-local-static
    export TMS_S3_BUCKET_DOCUMENTS=tms-local-documents TMS_S3_BUCKET_EXPORTS=tms-local-proofs
    export TMS_PUBLIC_URL=http://localhost:$site_port
    export TMS_TRACKING_PROVIDER=simulated   # thiết bị GSHT giả lập, nhà cung cấp thật chờ ADR-08
    export TMS_MAIL_SENDER=memory         # hộp thư giả; luồng tracking-notify đọc qua /outbound-messages
    # Mọi lần đăng nhập của Playwright đến từ cùng một địa chỉ; ngưỡng thật (20/phút) sẽ chặn giữa chừng.
    export TMS_SECURITY_LOGIN_RATE_LIMIT=1000
    nohup java -Xmx1g -jar "$jar" >"$logs/app.log" 2>&1 &
    echo $! >"$work/app.pid"
  )
  if ! wait_for "ứng dụng UP (Flyway xong)" 180 curl -fs http://localhost:8080/actuator/health; then
    tail -100 "$logs/app.log"
    return 1
  fi

  DATABASE_URL="postgres://tms_app:$TMS_APP_PASSWORD@localhost:5432/tms" TMS_ENV=local \
    bash "$repo/ops/seed/run.sh"
  # Seed ghi casbin_rule thẳng vào bảng và tăng authz_policy_version; ứng dụng chỉ nạp lại chính sách sau lần so
  # phiên bản kế tiếp (tối đa 60 s, ADR-21). Chờ tới khi Quản trị thật sự có quyền, kẻo luồng đầu bị 403.
  if ! wait_for "chính sách quyền đã nạp lại sau seed" 120 admin_has_permissions; then
    return 1
  fi

  # Caddyfile thật, chỉ đổi upstream "app:8080" thành ứng dụng chạy trên máy runner.
  sed 's/app:8080/127.0.0.1:8080/g' "$repo/infra/Caddyfile" >"$work/Caddyfile"
  rm -rf "$work/web"
  mkdir -p "$work/web"
  cp -r "$repo/frontend/apps/admin/dist" "$work/web/admin"
  cp -r "$repo/frontend/apps/driver/dist" "$work/web/driver"
  local image
  image=$(sed -n 's/^    image: \(caddy:[^ ]*\).*/\1/p' "$repo/infra/compose.yaml")
  docker rm -f "$caddy" >/dev/null 2>&1 || true
  docker run -d --name "$caddy" --network host \
    -e TMS_SITE_ADDRESS="http://localhost:$site_port" \
    -e TMS_STATIC_ORIGIN=http://localhost:9000 -e TMS_PROOFS_ORIGIN=http://localhost:9000 \
    -v "$work/Caddyfile:/etc/caddy/Caddyfile:ro" -v "$work/web:/srv:ro" "$image" >/dev/null
  wait_for "Caddy phục vụ web quản trị" 30 curl -fs "http://localhost:$site_port/"
  wait_for "Caddy phục vụ app tài xế" 30 curl -fs "http://localhost:$site_port/driver/"
  wait_for "Caddy chuyển /api sang ứng dụng" 30 curl -fs "http://localhost:$site_port/actuator/health"
  echo "Stack E2E: http://localhost:$site_port (tài xế: /driver/)"
}

sql() { compose exec -T db psql -U postgres -d tms -v ON_ERROR_STOP=1 -At -c "$1"; }

outbox_empty() {
  [ "$(sql 'select count(*) from shared.event_publication where completion_date is null')" = 0 ]
}

# Năm view kiểm tra nhất quán, không lọc tuổi 15 phút như việc nền: dữ liệu vừa tạo nên phải chờ hết sự kiện trước.
check() {
  wait_for "mọi sự kiện đã xử lý" 120 outbox_empty
  local view rows failed=0
  for view in pending_tasks cancelled_orders lost_orders trip_km shared_resources; do
    rows=$(sql "select item_id, related_id, changed_at from reporting.v_check_$view order by changed_at")
    if [ -n "$rows" ]; then
      printf 'FAIL v_check_%s (item_id|related_id|changed_at):\n%s\n' "$view" "$rows"
      failed=1
    else
      echo "ok   v_check_$view"
    fi
  done
  return "$failed"
}

collect_logs() {
  mkdir -p "$logs"
  compose logs --no-color >"$logs/compose.log" 2>&1 || true
  docker logs "$caddy" >"$logs/caddy.log" 2>&1 || true
}

down() {
  if [ -f "$work/app.pid" ]; then kill "$(cat "$work/app.pid")" 2>/dev/null || true; fi
  docker rm -f "$caddy" >/dev/null 2>&1 || true
  compose down -v >/dev/null 2>&1 || true
}

case "${1:-}" in
  up) up ;;
  check) check ;;
  logs) collect_logs ;;
  down) down ;;
  *)
    echo "Dùng: $0 up|check|logs|down" >&2
    exit 2
    ;;
esac
