#!/usr/bin/env bash
# Ảnh tms-postgres (infra/postgres): đúng kiến trúc ARM64, có PostGIS và pgBackRest, khởi tạo đủ vai trò,
# cấu hình pgBackRest đọc được. Cần Docker (và QEMU nếu máy không phải ARM64). Chạy trên CI của PR.
# shellcheck disable=SC2329 # hàm gọi gián tiếp qua check và trap
set -euo pipefail

tests=$(cd "$(dirname "$0")" && pwd)
infra=$(dirname "$tests")
image=tms-postgres:ci
db=tms-postgres-test-$$
failed=0

cleanup() { docker rm -f -v "$db" >/dev/null 2>&1 || true; }
trap cleanup EXIT

check() {
  local what=$1
  shift
  if "$@"; then echo "ok   $what"; else
    echo "FAIL $what"
    failed=1
  fi
}
has() { grep -qF -- "$2" <<<"$1"; }
lacks() { ! grep -qiE -- "$2" <<<"$1"; }
run() { docker run --rm --platform linux/arm64 --entrypoint "$1" "$image" "${@:2}"; }

docker build --platform linux/arm64 -t "$image" "$infra/postgres"

check "kiến trúc ARM64" has "$(run uname -m)" aarch64
check "PostgreSQL 18" has "$(run postgres --version)" "(PostgreSQL) 18"
check "có pgBackRest" has "$(run pgbackrest version)" "pgBackRest 2."
check "có PostGIS" run test -f /usr/share/postgresql/18/extension/postgis.control
check "có chứng chỉ gốc để nói chuyện với S3" run test -s /etc/ssl/certs/ca-certificates.crt

# gosu dựng lại bằng đúng bản Go ghim trong Dockerfile: bản kèm ảnh gốc còn lỗ hổng đã có bản vá (Đ-33).
go=$(sed -n 's/^FROM .*golang:\([0-9.]*\)-trixie@.*/\1/p' "$infra/postgres/Dockerfile")
check "Dockerfile ghim bản Go dựng gosu" test -n "$go"
check "gosu 1.20 dựng bằng bản Go đã ghim, cho ARM64" has "$(run gosu --version)" "1.20 (go$go on linux/arm64"
check "gosu hạ quyền được xuống postgres" has "$(run gosu postgres id -un)" postgres

# Cấu hình hợp lệ: info phải đi tới bước nói chuyện với kho (không có kho thật), không lỗi tuỳ chọn.
# pgBackRest từ chối chạy bằng root, nên chạy bằng postgres như archive_command và deploy.sh.
info=$(docker run --rm --platform linux/arm64 --user postgres \
  -e PGBACKREST_REPO1_S3_BUCKET=example -e PGBACKREST_REPO1_S3_REGION=ap-southeast-1 \
  -e PGBACKREST_REPO1_S3_ENDPOINT=s3.invalid -e PGBACKREST_IO_TIMEOUT=5 --entrypoint pgbackrest \
  "$image" --stanza=tms info 2>&1 || true)
echo "$info"
check "pgBackRest đọc được stanza tms" has "$info" "stanza: tms"
check "cấu hình pgBackRest không lỗi tuỳ chọn" lacks "$info" "invalid option|requires option|ERROR: \\[0(31|32|37)\\]"

docker run -d --platform linux/arm64 --name "$db" \
  -e POSTGRES_PASSWORD=ci-superuser -e TMS_OWNER_PASSWORD=ci-owner \
  -e TMS_APP_PASSWORD=ci-app -e TMS_READONLY_PASSWORD=ci-readonly "$image" >/dev/null
ready=0
for _ in $(seq 1 150); do # giả lập ARM64 nên initdb chậm
  if docker exec "$db" pg_isready -h 127.0.0.1 -U postgres -d tms >/dev/null 2>&1; then
    ready=1
    break
  fi
  sleep 2
done
check "khởi tạo xong" test "$ready" = 1

query() { docker exec "$db" psql -U postgres -d tms -Atc "$1"; }
check "ba vai trò" has "$(query "select string_agg(rolname, ',' order by rolname) from pg_roles where rolname like 'tms\\_%'")" "tms_app,tms_owner,tms_readonly"
check "PostGIS 3.6 chạy được" has "$(query 'select postgis_lib_version()')" "3.6."
check "extension postgis, pg_trgm" has "$(query "select string_agg(extname, ',' order by extname) from pg_extension where extname in ('postgis','pg_trgm')")" "pg_trgm,postgis"
check "dữ liệu nằm dưới /var/lib/postgresql/18/docker" has "$(query 'show data_directory')" "/var/lib/postgresql/18/docker"
check "pg1-path của pgBackRest trỏ đúng thư mục dữ liệu" has "$(docker exec "$db" cat /etc/pgbackrest/pgbackrest.conf)" "pg1-path=/var/lib/postgresql/18/docker"
check "thư mục spool ghi được" docker exec -u postgres "$db" test -w /var/spool/pgbackrest

if [ "$failed" != 0 ]; then docker logs "$db" 2>&1 | tail -40; fi
exit "$failed"
