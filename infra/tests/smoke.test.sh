#!/usr/bin/env bash
# infra/bin/smoke.sh với API và S3 giả (fixtures/smoke_api.py): tải ảnh bị từ chối, xuất file lỗi hoặc không xong thì
# lần triển khai phải đỏ; thiếu tài khoản thì nói rõ là bỏ qua; không in mật khẩu, cookie hay địa chỉ ký sẵn.
# shellcheck disable=SC2329 # hàm gọi qua check
set -euo pipefail

tests=$(cd "$(dirname "$0")" && pwd)
infra=$(dirname "$tests")
work=$(mktemp -d)
server=
stop() { if [ -n "$server" ]; then kill "$server" 2>/dev/null || true; wait "$server" 2>/dev/null || true; fi; server=; }
trap 'stop; rm -rf "$work"' EXIT
failed=0

check() {
  local what=$1
  shift
  if "$@"; then echo "ok   $what"; else
    echo "FAIL $what"
    failed=1
  fi
}
says() { grep -qF -- "$1" "$work/out"; }
silent() { ! grep -qE 'pass-w0rd|SIGNED|SESSION|XSRF|\+849' "$work/out"; }

run() { # run <tình huống> [BIẾN=giá trị…]: đặt $status, đầu ra ở $work/out, các lần gọi ở $work/log
  local mode=$1
  shift
  stop
  rm -f "$work/port"
  : >"$work/log"
  python3 "$tests/fixtures/smoke_api.py" "$work/port" "$work/log" "$mode" &
  server=$!
  for _ in $(seq 1 50); do
    if [ -s "$work/port" ]; then break; fi
    sleep 0.1
  done
  status=0
  env SMOKE_RETRIES=1 SMOKE_EXPORT_TRIES=2 "$@" \
    bash "$infra/bin/smoke.sh" "http://127.0.0.1:$(cat "$work/port")" >"$work/out" 2>&1 || status=$?
}
office=(SMOKE_PHONE=+84900000001 SMOKE_PASSWORD=pass-w0rd)
driver=(SMOKE_DRIVER_PHONE=+84900000005 SMOKE_DRIVER_PASSWORD=pass-w0rd)

run ok "${office[@]}" "${driver[@]}"
check "đủ tài khoản thì xanh" test "$status" = 0
check "báo đã tải ảnh" says "ok   tải ảnh lên S3"
check "báo đã xuất và tải file" says "ok   xuất và tải file"
check "khoá ảnh cố định, lần sau ghi đè lần trước" grep -qxE \
  'KEY proofs/0193a6d1-0000-7000-8000-000000000001/2020/01/[0-9a-f-]{36}\.jpg' "$work/log"
check "xuất với khoảng ngày không có đơn nào" grep -qF \
  "GET /api/v1/orders/export?fromDate=2000-01-01T00:00:00Z&toDate=2000-01-02T00:00:00Z" "$work/log"
check "không in bí mật" silent

check "in trạng thái tích hợp" says "tích hợp PUSH OFF"

run no-settings-permission "${office[@]}" "${driver[@]}"
check "thiếu quyền tham số thì vẫn xanh" test "$status" = 0
check "nói rõ bỏ qua trạng thái tích hợp" says "bỏ qua: trạng thái tích hợp (HTTP 403"

run upload-refused "${office[@]}" "${driver[@]}"
check "S3 từ chối ảnh thì đỏ" test "$status" != 0
check "nói rõ S3 từ chối" says "S3 từ chối ảnh thử: HTTP 403"
check "không in bí mật khi S3 từ chối" silent

run export-failed "${office[@]}" "${driver[@]}"
check "xuất file FAILED (vẫn HTTP 200) thì đỏ" test "$status" != 0
check "nói rõ trạng thái" says "xuất file thử thất bại: FAILED"

run export-slow "${office[@]}" "${driver[@]}"
check "xuất file mãi không xong thì đỏ" test "$status" != 0
check "nói rõ còn RUNNING" says "xuất file thử chưa xong: RUNNING"

run download-refused "${office[@]}" "${driver[@]}"
check "không tải được file xuất thì đỏ" test "$status" != 0
check "không in bí mật khi tải lỗi" silent

run ok
check "không có tài khoản thì vẫn xanh" test "$status" = 0
check "nói rõ bỏ qua xuất file" says "bỏ qua: đăng nhập kiểm thử, sos.hotline và xuất file"
check "nói rõ bỏ qua tải ảnh" says "bỏ qua: sự kiện tài xế và tải ảnh"

exit "$failed"
