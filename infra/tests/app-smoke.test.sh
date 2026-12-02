#!/usr/bin/env bash
# Ảnh tms-app chạy thật với ảnh tms-postgres và Redis: profile aws, Flyway bằng tms_owner, /actuator/health UP.
# Build cho kiến trúc của máy chạy (nhanh); ARM64 kiểm riêng ở bước build ảnh. Cần Docker và JAR đã đóng gói.
# shellcheck disable=SC2329 # cleanup gọi qua trap
set -euo pipefail

tests=$(cd "$(dirname "$0")" && pwd)
repo=$(dirname "$(dirname "$tests")")
id=tms-smoke-$$
redis_image=$(sed -n 's/^    image: \(redis:[^ ]*\).*/\1/p' "$repo/infra/compose.yaml")

cleanup() {
  local status=$?
  if [ "$status" != 0 ]; then
    docker logs "$id-db" 2>&1 | tail -30 || true
    docker logs "$id-app" 2>&1 | tail -60 || true
  fi
  docker rm -f -v "$id-app" "$id-db" "$id-redis" >/dev/null 2>&1 || true
  docker network rm "$id" >/dev/null 2>&1 || true
}
trap cleanup EXIT

docker build -q -t tms-postgres:smoke "$repo/infra/postgres" >/dev/null
docker build -q -t tms-app:smoke "$repo/backend" >/dev/null

docker network create "$id" >/dev/null
docker run -d --name "$id-db" --network "$id" --network-alias db \
  -e POSTGRES_PASSWORD=ci-superuser -e TMS_OWNER_PASSWORD=ci-owner \
  -e TMS_APP_PASSWORD=ci-app -e TMS_READONLY_PASSWORD=ci-readonly tms-postgres:smoke >/dev/null
docker run -d --name "$id-redis" --network "$id" --network-alias redis "$redis_image" \
  redis-server --requirepass ci-redis --save "" --appendonly no >/dev/null

for _ in $(seq 1 60); do
  if docker exec "$id-db" pg_isready -h 127.0.0.1 -U postgres -d tms >/dev/null 2>&1; then break; fi
  sleep 1
done

# cùng tên biến với /opt/tms/.env trên máy chủ (infra/.env.server.example)
docker run -d --name "$id-app" --network "$id" -p 127.0.0.1::8080 \
  -e JAVA_TOOL_OPTIONS="-Xmx768m -XX:+UseCompactObjectHeaders -XX:+ExitOnOutOfMemoryError" \
  -e TMS_ENV=staging -e DB_URL=jdbc:postgresql://db:5432/tms \
  -e DB_APP_USER=tms_app -e DB_APP_PASSWORD=ci-app \
  -e DB_OWNER_USER=tms_owner -e DB_OWNER_PASSWORD=ci-owner \
  -e REDIS_URL=redis://:ci-redis@redis:6379 \
  -e S3_REGION=ap-southeast-1 -e S3_BUCKET_PROOFS=ci-proofs -e S3_BUCKET_STATIC=ci-static \
  tms-app:smoke >/dev/null
base="http://127.0.0.1:$(docker port "$id-app" 8080/tcp | head -1 | sed 's/.*://')"

# health không tính Redis (tab 8), nên kiểm riêng: ứng dụng đã đăng ký kênh quyền đúng môi trường
subscribed() {
  local count
  for _ in $(seq 1 30); do
    count=$(docker exec "$id-redis" redis-cli -a ci-redis --no-auth-warning \
      pubsub numsub tms:staging:authz:policy-changed | tail -1)
    if [ "$count" -ge 1 ]; then return 0; fi
    sleep 1
  done
  return 1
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
    exit 0
  fi
  if [ "$(docker inspect -f '{{.State.Running}}' "$id-app")" != true ]; then break; fi
  sleep 2
done

echo "FAIL ứng dụng không khoẻ"
exit 1
