#!/usr/bin/env bash
set -euo pipefail

# Nạp dữ liệu giả lập ban đầu (P05-T08) vào PostgreSQL local hoặc staging.
# Yêu cầu: biến DATABASE_URL (hoặc PGHOST/PGPORT/PGDATABASE/PGUSER/PGPASSWORD) và psql.
# Bắt buộc: TMS_ENV=local hoặc staging (không ngầm định, để không lỡ tạo tài khoản demo ở nơi khác).
# Tuỳ chọn: DEMO_PASSWORD_HASH (mặc định là Argon2id hash của chuỗi demo 'AnLog!2026#Demo').

# Chế độ một năm (P17-T03): bash ops/seed/run.sh --days=365 [--trips-per-day=250]
# Cần TMS_OWNER_DATABASE_URL (tài khoản chủ bảng, tạo được phân vùng vị trí) và đã nạp seed thường trước.
DAYS=""
TRIPS_PER_DAY=250
for arg in "$@"; do
  case "$arg" in
    --days=*) DAYS="${arg#--days=}" ;;
    --trips-per-day=*) TRIPS_PER_DAY="${arg#--trips-per-day=}" ;;
    *) echo "Tham số không hợp lệ: $arg" >&2; exit 1 ;;
  esac
done

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

if [[ "${TMS_ENV:-}" != "local" && "${TMS_ENV:-}" != "staging" ]]; then
  echo "ops/seed chỉ chạy khi đặt TMS_ENV=local hoặc TMS_ENV=staging." >&2
  exit 1
fi

# Argon2id hash hợp lệ (Spring Security Argon2PasswordEncoder defaultsForSpringSecurity_v5_8) cho mật khẩu demo 'AnLog!2026#Demo'
DEMO_PASSWORD_HASH="${DEMO_PASSWORD_HASH:-\$argon2id\$v=19\$m=16384,t=2,p=1\$qv6c3fvbey/KMpZZ3UQXww\$mhyFNlttjygyDvCbtbMnmtBI0lSf/QTvgBUlPKUtDco}"

if [[ -n "$DAYS" ]]; then
  [[ "$DAYS" =~ ^[0-9]+$ && "$TRIPS_PER_DAY" =~ ^[0-9]+$ ]] || { echo "--days và --trips-per-day phải là số nguyên." >&2; exit 1; }
  : "${TMS_OWNER_DATABASE_URL:?--days cần TMS_OWNER_DATABASE_URL (tài khoản chủ bảng)}"
  psql "$TMS_OWNER_DATABASE_URL" -v days="$DAYS" -v trips_per_day="$TRIPS_PER_DAY" -f "$SCRIPT_DIR/seed-year.sql"
  echo "Đã nạp dữ liệu giả lập $DAYS ngày ($TRIPS_PER_DAY chuyến/ngày, mã SIM-*)."
  exit 0
fi

if [[ -n "${DATABASE_URL:-}" ]]; then
  psql "$DATABASE_URL" -v ON_ERROR_STOP=1 -v demo_password_hash="$DEMO_PASSWORD_HASH" -f "$SCRIPT_DIR/seed.sql"
else
  psql -v ON_ERROR_STOP=1 -v demo_password_hash="$DEMO_PASSWORD_HASH" -f "$SCRIPT_DIR/seed.sql"
fi

echo "Đã nạp xong dữ liệu giả lập P05 (5 vai trò, 5 loại xe, 30 xe, 60 tài xế, 40 khách hàng, 300 địa điểm, 1 chuyến demo)."
