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

# Tab 8 còn yêu cầu đăng nhập tài khoản kiểm thử, mở màn hình điều phối, gửi sự kiện tài xế giả và cảnh báo khi
# sos.hotline trống (Đ-19). Chưa có đăng nhập (P04) và các màn hình đó nên chưa kiểm.
echo "bỏ qua: đăng nhập, màn hình điều phối, sự kiện tài xế, sos.hotline (từ P04)"
