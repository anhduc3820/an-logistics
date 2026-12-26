#!/usr/bin/env bash
# Chạy Caddy thật với infra/Caddyfile: định tuyến, cache, header bảo mật, SSE, nén và nhật ký (tab 7, tab 8).
# Cần Docker, curl, python3. Chạy trên CI của PR.
# shellcheck disable=SC2329 # cleanup, has, lacks được gọi gián tiếp qua trap và check
set -euo pipefail

tests=$(cd "$(dirname "$0")" && pwd)
infra=$(dirname "$tests")
# cùng ảnh với compose.yaml, để Dependabot nâng một nơi là đủ
image=$(sed -n 's/^    image: \(caddy:[^ ]*\).*/\1/p' "$infra/compose.yaml")
caddy=tms-caddy-test-$$
upstream_pid=
failed=0

cleanup() {
  docker rm -f "$caddy" >/dev/null 2>&1 || true
  if [ -n "$upstream_pid" ]; then kill "$upstream_pid" 2>/dev/null || true; fi
}
trap cleanup EXIT

check() { # check "mô tả" lệnh…
  local what=$1
  shift
  if "$@"; then echo "ok   $what"; else
    echo "FAIL $what"
    failed=1
  fi
}
has() { grep -qiF -- "$2" <<<"$1"; }
lacks() { ! has "$1" "$2"; }

caddy_env=(
  -e TMS_SITE_ADDRESS=:80
  -e TMS_STATIC_ORIGIN=https://static.example
  -e TMS_PROOFS_ORIGIN=https://proofs.example
  -e TMS_ANDROID_PACKAGE=vn.anlogistics.tms.driver
  -e TMS_ANDROID_SHA256=AA:BB:CC:DD
)

check "caddy validate" docker run --rm "${caddy_env[@]}" -v "$infra/Caddyfile:/etc/caddy/Caddyfile:ro" \
  "$image" caddy validate --config /etc/caddy/Caddyfile --adapter caddyfile

python3 "$tests/fixtures/upstream.py" 0.0.0.0 8080 &
upstream_pid=$!

docker run -d --name "$caddy" --add-host app:host-gateway -p 127.0.0.1::80 "${caddy_env[@]}" \
  -v "$infra/Caddyfile:/etc/caddy/Caddyfile:ro" -v "$tests/fixtures/web:/srv:ro" "$image" >/dev/null
base="http://127.0.0.1:$(docker port "$caddy" 80/tcp | head -1 | sed 's/.*://')"
for _ in $(seq 1 50); do
  if curl -fs -o /dev/null "$base/"; then break; fi
  sleep 0.2
done

headers() { curl -s -D - -o /dev/null "$@" | tr -d '\r'; }
body() { curl -s "$@"; }
status() { curl -s -o /dev/null -w '%{http_code}' "$@"; }

# --- định tuyến
check "/api/* tới ứng dụng" has "$(body "$base/api/anything")" "upstream-ok path=/api/anything"
check "/p/* tới ứng dụng" has "$(body "$base/p/abc123")" "upstream-ok path=/p/abc123"
check "/t/* tới ứng dụng" has "$(body "$base/t/abc123")" "upstream-ok path=/t/abc123"
check "/actuator/health tới ứng dụng" has "$(body "$base/actuator/health")" "upstream-ok path=/actuator/health"
# Actuator chỉ đệm kết quả health khi không có tham số: để lọt query thì lách được bộ đệm (tab 7, Đ-33)
check "/actuator/health bị bỏ chuỗi truy vấn" has "$(body "$base/actuator/health?x=1")" \
  "upstream-ok path=/actuator/health query=[]"
check "/api/* giữ chuỗi truy vấn" has "$(body "$base/api/anything?x=1")" "query=[x=1]"
for path in /actuator/env /actuator/prometheus /actuator/health/liveness; do
  check "$path trả 404" test "$(status "$base$path")" = 404
done
check "/ là web điều phối" has "$(body "$base/")" "admin-index"
check "đường dẫn SPA rơi về index.html (admin)" has "$(body "$base/orders/123")" "admin-index"
check "/driver/ là ứng dụng tài xế" has "$(body "$base/driver/")" "driver-index"
check "đường dẫn SPA rơi về index.html (driver)" has "$(body "$base/driver/trips/1")" "driver-index"
check "/driver chuyển sang /driver/" has "$(headers "$base/driver")" "location: /driver/"

# --- giới hạn thân yêu cầu ở /api/* (Đ-72): lô tài xế lớn nhất đi qua, thân quá 2 MB bị chặn trước ứng dụng
post() { head -c "$1" /dev/zero | curl -s -w ' status=%{http_code}' -H 'Expect:' --data-binary @- "$base/api/v1/driver/events:batch"; }
check "thân 1 MB tới ứng dụng" has "$(post 1000000)" "upstream-ok size=1000000"
oversized=$(post 3000000)
check "thân 3 MB trả 413" has "$oversized" "status=413"
check "thân 3 MB không tới ứng dụng" lacks "$oversized" "upstream-ok"

# --- Digital Asset Links cho vỏ Android (P23-T01): JSON hợp lệ, không rơi vào SPA admin, không qua /driver/*
links=$(body "$base/.well-known/assetlinks.json")
check "assetlinks.json trả 200" test "$(status "$base/.well-known/assetlinks.json")" = 200
check "assetlinks.json là application/json" has "$(headers "$base/.well-known/assetlinks.json")" "content-type: application/json"
check "assetlinks.json không phải index.html" lacks "$links" "admin-index"
check "assetlinks.json khai đúng gói và dấu vân tay" python3 -c 'import json,sys
d = json.loads(sys.argv[1])[0]
assert d["relation"] == ["delegate_permission/common.handle_all_urls"]
assert d["target"]["namespace"] == "android_app"
assert d["target"]["package_name"] == "vn.anlogistics.tms.driver"
assert d["target"]["sha256_cert_fingerprints"] == ["AA:BB:CC:DD"]' "$links"
check "đường dẫn khác dưới /.well-known/ trả 404" test "$(status "$base/.well-known/khong-co")" = 404
check "/driver/.well-known/assetlinks.json không phải assetlinks" lacks "$(body "$base/driver/.well-known/assetlinks.json")" "android_app"

# chưa đặt biến thì không công bố khoá nào
bare=tms-caddy-test-bare-$$
docker run -d --name "$bare" -p 127.0.0.1::80 -e TMS_SITE_ADDRESS=:80 -e TMS_STATIC_ORIGIN=https://static.example \
  -e TMS_PROOFS_ORIGIN=https://proofs.example -v "$infra/Caddyfile:/etc/caddy/Caddyfile:ro" \
  -v "$tests/fixtures/web:/srv:ro" "$image" >/dev/null
bare_base="http://127.0.0.1:$(docker port "$bare" 80/tcp | head -1 | sed 's/.*://')"
for _ in $(seq 1 50); do
  if curl -fs -o /dev/null "$bare_base/"; then break; fi
  sleep 0.2
done
check "chưa đặt khoá ký thì assetlinks.json trả 404" test "$(status "$bare_base/.well-known/assetlinks.json")" = 404
docker rm -f "$bare" >/dev/null 2>&1 || true

# --- cache
for path in / /orders/123 /sw.js /driver/ /driver/sw.js /driver/manifest.webmanifest; do
  check "$path no-cache" has "$(headers "$base$path")" "cache-control: no-cache"
done
year="cache-control: public, max-age=31536000, immutable"
check "file băm của admin cache 1 năm" has "$(headers "$base/assets/app-3f9a2c1b.js")" "$year"
check "file băm của driver cache 1 năm" has "$(headers "$base/driver/assets/main-9d41e0aa.js")" "$year"
check "file băm không tồn tại không được cache 1 năm" lacks "$(headers "$base/assets/gone-00000000.js")" "immutable"

# --- header bảo mật ở mọi loại phản hồi
for path in / /api/anything /actuator/env /driver/; do
  h=$(headers "$base$path")
  check "HSTS $path" has "$h" "strict-transport-security: max-age=31536000; includeSubDomains"
  check "nosniff $path" has "$h" "x-content-type-options: nosniff"
  check "referrer $path" has "$h" "referrer-policy: strict-origin-when-cross-origin"
  check "permissions $path" has "$h" "permissions-policy: camera=(self), geolocation=(self)"
  check "CSP $path" has "$h" "content-security-policy:"
done
csp=$(headers "$base/" | grep -i '^content-security-policy:')
for directive in "default-src 'self'" "frame-ancestors 'none'" "object-src 'none'" "base-uri 'self'" \
  "script-src 'self';" "worker-src 'self' blob:" \
  "connect-src 'self' https://static.example https://proofs.example" \
  "img-src 'self' data: blob: https://static.example https://proofs.example"; do
  check "CSP có $directive" has "$csp" "$directive"
done
check "CSP không có unsafe-eval" lacks "$csp" "unsafe-eval"
check "CSP không có nguồn *" test -z "$(grep -E '(^| )\*($|[ ;])' <<<"$csp" || true)"
check "không quảng bá HTTP/3 (cổng UDP không mở)" lacks "$(headers "$base/")" "alt-svc"

# --- SSE không bị đệm (kể cả khi bật nén): dòng đầu tới trước khi thượng nguồn đóng
sse=$(curl -sN --compressed --max-time 3 "$base/api/sse" || true)
check "SSE tới ngay dòng đầu" has "$sse" "data: first"
check "SSE chưa phải chờ dòng sau" lacks "$sse" "data: second"

# --- nén và IP thật
check "nén zstd" has "$(headers -H 'Accept-Encoding: zstd' "$base/assets/app-3f9a2c1b.js")" "content-encoding: zstd"
check "X-Forwarded-For giả bị ghi đè" lacks "$(body -H 'X-Forwarded-For: 203.0.113.9' "$base/api/echo")" "203.0.113.9"
# ứng dụng tin header chuyển tiếp (forward-headers-strategy), nên header Caddy không tự ghi đè phải bị bỏ
for path in /api/echo /p/ma-anh /t/ma-theo-doi /actuator/health; do
  spoofed=$(body -H 'Forwarded: for=203.0.113.9;host=gia.example' -H 'X-Forwarded-Prefix: /gia-prefix' \
    -H 'X-Forwarded-Port: 4444' -H 'X-Forwarded-Ssl: gia-ssl' "$base$path")
  check "$path tới ứng dụng" has "$spoofed" "upstream-ok"
  check "$path không mang header chuyển tiếp giả" has "$spoofed" "extra=[None, None, None, None]"
done

# --- nhật ký: JSON, không cookie, không Authorization, không mã ảnh, không chuỗi truy vấn
body -H 'Authorization: Bearer sentinel-auth' -H 'Cookie: SESSION=sentinel-cookie' \
  "$base/api/echo?phone=sentinel-query" >/dev/null
body "$base/p/sentinel-code?x=sentinel-query" >/dev/null
body "$base/t/sentinel-track?x=sentinel-query" >/dev/null
# đường dẫn khác hoa thường hoặc thừa dấu / vẫn tới ứng dụng nên cũng phải che
body "$base/P/sentinel-upper" >/dev/null
body --path-as-is "$base//p/sentinel-slash" >/dev/null
kill "$upstream_pid" 2>/dev/null || true
wait "$upstream_pid" 2>/dev/null || true
upstream_pid=
body -H 'Cookie: SESSION=sentinel-cookie' "$base/api/echo?phone=sentinel-error" >/dev/null
body "$base/p/sentinel-errorcode" >/dev/null
sleep 1
logs=$(docker logs "$caddy" 2>&1)
check "nhật ký truy cập có mặt, đã che mã ảnh" has "$logs" '"uri":"/p/***'
check "nhật ký đã che mã theo dõi đơn" has "$logs" '"uri":"/t/***'
check "nhật ký không có giá trị nhạy cảm" lacks "$logs" "sentinel"
check "nhật ký là JSON một dòng" python3 -c 'import json,sys
for line in sys.argv[1].splitlines():
    if line.startswith("{"):
        json.loads(line)
assert any("http.log.access" in line for line in sys.argv[1].splitlines())' "$logs"

if [ "$failed" != 0 ]; then
  echo "--- nhật ký Caddy"
  echo "$logs"
fi
exit "$failed"
