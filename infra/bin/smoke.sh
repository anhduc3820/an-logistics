#!/usr/bin/env bash
# Kiểm tra nhanh sau triển khai (tab 8): bash smoke.sh https://<miền>
# SMOKE_RESOLVE (miền:cổng:địa chỉ) để gọi từ chính máy đó; SMOKE_RETRIES mặc định 10.
set -euo pipefail

url=${1:?cách dùng: smoke.sh https://<miền>}
body=$(curl --fail --silent --show-error --retry "${SMOKE_RETRIES:-10}" --retry-delay 6 --retry-all-errors \
  --max-time 15 ${SMOKE_RESOLVE:+--resolve "$SMOKE_RESOLVE"} "$url/actuator/health")
if ! grep -q '"status":"UP"' <<<"$body"; then
  echo "health không UP: $body" >&2
  exit 1
fi
echo "ok   /actuator/health UP"

# Kiểm tra đăng nhập tài khoản kiểm thử trên staging khi có SMOKE_PHONE và SMOKE_PASSWORD (P04-T01, tab 8).
if [[ -n "${SMOKE_PHONE:-}" && -n "${SMOKE_PASSWORD:-}" ]]; then
  cookie_jar=$(mktemp)
  trap 'rm -f "$cookie_jar"' EXIT
  login_status=$(curl --silent --show-error --output /dev/null --write-out '%{http_code}' \
    --max-time 15 ${SMOKE_RESOLVE:+--resolve "$SMOKE_RESOLVE"} \
    -c "$cookie_jar" -H 'Content-Type: application/json' \
    -d "{\"phone\":\"$SMOKE_PHONE\",\"password\":\"$SMOKE_PASSWORD\",\"client\":\"WEB\"}" \
    "$url/api/v1/auth/login")
  if [[ "$login_status" != "200" ]]; then
    echo "đăng nhập kiểm thử thất bại: HTTP $login_status" >&2
    exit 1
  fi
  echo "ok   /api/v1/auth/login 200"
  settings_body=$(curl --fail --silent --show-error --max-time 15 ${SMOKE_RESOLVE:+--resolve "$SMOKE_RESOLVE"} \
    -b "$cookie_jar" "$url/api/v1/settings")
  if grep -q '"key":"sos.hotline","type":"STRING","value":""' <<<"$settings_body"; then
    echo "CẢNH BÁO: tham số sos.hotline đang trống (Đ-19)" >&2
  else
    echo "ok   sos.hotline đã cấu hình"
  fi
else
  echo "bỏ qua: đăng nhập kiểm thử và kiểm tra sos.hotline (chưa đặt SMOKE_PHONE/SMOKE_PASSWORD)"
fi

echo "bỏ qua: màn hình điều phối, sự kiện tài xế (từ P06+)"
