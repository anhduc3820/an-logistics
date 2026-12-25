#!/usr/bin/env bash
# Kiểm tra nhanh sau triển khai (tab 8): bash smoke.sh https://<miền>
# SMOKE_RESOLVE (miền:cổng:địa chỉ) để gọi từ chính máy đó; SMOKE_RETRIES mặc định 10.
# SMOKE_PHONE, SMOKE_PASSWORD: tài khoản văn phòng đọc được tham số và đơn hàng (đăng nhập, sos.hotline, xuất file).
# SMOKE_DRIVER_PHONE, SMOKE_DRIVER_PASSWORD: tài khoản tài xế (lô sự kiện, tải ảnh lên S3).
# Nhật ký workflow là công khai: không in mật khẩu, cookie hay địa chỉ ký sẵn, không tải dữ liệu khách hàng.
set -euo pipefail

url=${1:?cách dùng: smoke.sh https://<miền>}
body=$(curl --fail --silent --show-error --retry "${SMOKE_RETRIES:-10}" --retry-delay 6 --retry-all-errors \
  --max-time 15 ${SMOKE_RESOLVE:+--resolve "$SMOKE_RESOLVE"} "$url/actuator/health")
if ! grep -q '"status":"UP"' <<<"$body"; then
  echo "health không UP: $body" >&2
  exit 1
fi
echo "ok   /actuator/health UP"

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

die() {
  echo "$*" >&2
  exit 1
}
request() {
  curl --silent --show-error --max-time 15 ${SMOKE_RESOLVE:+--resolve "$SMOKE_RESOLVE"} \
    -H 'Content-Type: application/json' -H 'X-App-Version: 1.0.0' "$@"
}
status_of() { request --output /dev/null --write-out '%{http_code}' "$@"; }
login() { # login <file cookie> <số điện thoại> <mật khẩu> <client>
  status_of -c "$1" -d "{\"phone\":\"$2\",\"password\":\"$3\",\"client\":\"$4\"}" "$url/api/v1/auth/login"
}
# đã có phiên thì mọi POST phải gửi lại mã CSRF (tab 7)
csrf() { awk '$6 == "XSRF-TOKEN" {print "X-XSRF-TOKEN: " $7}' "$1"; }
json() { python3 -c 'import json, sys; print(json.load(sys.stdin).get(sys.argv[1]) or "")' "$1"; }

# Văn phòng: đăng nhập, sos.hotline, xuất một file rỗng rồi tải về (ENG-003).
if [[ -n "${SMOKE_PHONE:-}" && -n "${SMOKE_PASSWORD:-}" ]]; then
  office=$work/office.cookies
  code=$(login "$office" "$SMOKE_PHONE" "$SMOKE_PASSWORD" WEB)
  [[ "$code" == 200 ]] || die "đăng nhập kiểm thử thất bại: HTTP $code"
  echo "ok   /api/v1/auth/login 200"

  settings_body=$(request --fail -b "$office" "$url/api/v1/settings")
  if grep -q '"key":"sos.hotline","type":"STRING","value":""' <<<"$settings_body"; then
    echo "CẢNH BÁO: tham số sos.hotline đang trống (Đ-19)" >&2
  else
    echo "ok   sos.hotline đã cấu hình"
  fi

  # Chỉ tên và ON/OFF (ENG-505). Tài khoản thiếu quyền tham số thì bỏ qua, không làm hỏng lần triển khai.
  code=$(request --output "$work/integrations.json" --write-out '%{http_code}' -b "$office" "$url/api/v1/integrations")
  if [[ "$code" == 200 ]]; then
    python3 -c 'import json, sys
for item in json.load(sys.stdin):
    print("     tích hợp", item["name"], item["state"])' <"$work/integrations.json"
  else
    echo "bỏ qua: trạng thái tích hợp (HTTP $code, tài khoản cần settings.manage)"
  fi

  # Khoảng ngày không có đơn nào: file chỉ có dòng tiêu đề. Tiền tố exports/ tự xoá sau 7 ngày (Đ-35).
  job=$(request --fail -b "$office" \
    "$url/api/v1/orders/export?fromDate=2000-01-01T00:00:00Z&toDate=2000-01-02T00:00:00Z")
  job_id=$(json jobId <<<"$job")
  export_status=
  for _ in $(seq 1 "${SMOKE_EXPORT_TRIES:-20}"); do
    job=$(request --fail -b "$office" "$url/api/v1/exports/$job_id")
    export_status=$(json status <<<"$job")
    case $export_status in
      DONE) break ;;
      FAILED) die "xuất file thử thất bại: FAILED" ;; # API vẫn trả HTTP 200
    esac
    sleep 3
  done
  [[ "$export_status" == DONE ]] || die "xuất file thử chưa xong: $export_status"
  # địa chỉ ký sẵn đi qua stdin, không nằm trên dòng lệnh; tắt --show-error để lỗi không kèm địa chỉ
  code=$(json downloadUrl <<<"$job" | sed 's/.*/url = "&"/' |
    curl --silent --max-time 30 --output "$work/export.xlsx" --write-out '%{http_code}' -K - || true)
  [[ "$code" == 200 && "$(head -c 2 "$work/export.xlsx")" == PK ]] || die "không tải được file xuất thử: HTTP $code"
  echo "ok   xuất và tải file"
else
  echo "bỏ qua: đăng nhập kiểm thử, sos.hotline và xuất file (chưa đặt SMOKE_PHONE/SMOKE_PASSWORD)"
fi

# Tài xế: lô sự kiện rỗng (P07-T02), rồi tải một ảnh nhỏ lên S3 bằng địa chỉ ký sẵn (ENG-003).
if [[ -n "${SMOKE_DRIVER_PHONE:-}" && -n "${SMOKE_DRIVER_PASSWORD:-}" ]]; then
  driver=$work/driver.cookies
  code=$(login "$driver" "$SMOKE_DRIVER_PHONE" "$SMOKE_DRIVER_PASSWORD" DRIVER_PWA)
  [[ "$code" == 200 ]] || die "đăng nhập tài xế kiểm thử thất bại: HTTP $code"
  code=$(status_of -b "$driver" -H "$(csrf "$driver")" \
    -d '{"deviceId":"0193a6d1-7c2e-7b10-9f3e-2b8c1d4e5f60","events":[]}' "$url/api/v1/driver/events:batch")
  [[ "$code" == 200 ]] || die "gửi lô sự kiện tài xế thất bại: HTTP $code"
  echo "ok   /api/v1/driver/events:batch 200"

  # Khoá cố định: việc dọn ảnh chỉ xoá ảnh có dòng trong cơ sở dữ liệu, nên mỗi lần chạy ghi đè lên cùng một ảnh.
  company=$(request --fail -b "$driver" "$url/api/v1/me" | json companyId)
  key=proofs/$company/2020/01/00000000-0000-7000-8000-000000000001.jpg
  photo=$work/photo.jpg
  printf '\xff\xd8\xff\xe0smoke\xff\xd9' >"$photo"
  code=$(request --output "$work/upload.json" --write-out '%{http_code}' -b "$driver" -H "$(csrf "$driver")" \
    -d "$(printf '{"key":"%s","contentType":"image/jpeg","contentLength":%d,"sha256":"%s"}' \
      "$key" "$(wc -c <"$photo")" "$(sha256sum "$photo" | cut -d' ' -f1)")" "$url/api/v1/driver/uploads")
  [[ "$code" == 200 ]] || die "xin địa chỉ tải ảnh thử thất bại: HTTP $code"
  python3 -c '
import json, sys
upload = json.load(sys.stdin)
print("url = " + json.dumps(upload["url"]))
for name, value in upload["headers"].items():
    print("header = " + json.dumps(name + ": " + value))' <"$work/upload.json" >"$work/put.curl"
  code=$(curl --silent --max-time 30 --output /dev/null --write-out '%{http_code}' \
    -X PUT --data-binary "@$photo" -K "$work/put.curl" || true)
  [[ "$code" == 200 ]] || die "S3 từ chối ảnh thử: HTTP $code"
  echo "ok   tải ảnh lên S3"
else
  echo "bỏ qua: sự kiện tài xế và tải ảnh (chưa đặt SMOKE_DRIVER_PHONE/SMOKE_DRIVER_PASSWORD)"
fi

echo "bỏ qua: màn hình điều phối (từ P09+)"
