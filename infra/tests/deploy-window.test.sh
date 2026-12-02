#!/usr/bin/env bash
# infra/bin/deploy-window.sh: khung 22:00–05:00 giờ Việt Nam (tab 8) và dạng tag vX.Y.Z.
# shellcheck disable=SC2329 # hàm gọi qua check
set -euo pipefail

tests=$(cd "$(dirname "$0")" && pwd)
script=$(dirname "$tests")/bin/deploy-window.sh
unset OUT_OF_WINDOW_REASON GITHUB_STEP_SUMMARY NOW_ISO
failed=0

check() {
  local what=$1
  shift
  if "$@"; then echo "ok   $what"; else
    echo "FAIL $what"
    failed=1
  fi
}
fails() { ! "$@" >/dev/null 2>&1; }

# at <HH:MM giờ Việt Nam> [lý do]
at() { NOW_ISO="2026-12-02T$1:00+07:00" OUT_OF_WINDOW_REASON="${2:-}" bash "$script" time >/dev/null 2>&1; }

check "21:59 chặn" fails at 21:59
check "22:00 cho" at 22:00
check "23:30 cho" at 23:30
check "00:00 cho" at 00:00
check "04:59 cho" at 04:59
check "05:00 chặn" fails at 05:00
check "12:00 chặn" fails at 12:00

# giờ của máy chạy không ảnh hưởng
for zone in UTC America/New_York; do
  check "15:00 UTC là 22:00 Việt Nam (TZ=$zone)" env TZ=$zone NOW_ISO=2026-12-02T15:00:00Z bash "$script" time
  check "14:59 UTC còn chặn (TZ=$zone)" fails env TZ=$zone NOW_ISO=2026-12-02T14:59:00Z bash "$script" time
done
check "giờ không đọc được thì chặn" fails env NOW_ISO=khong-phai-gio bash "$script" time

check "có lý do thì cho dù ngoài khung" at 12:00 "hotfix SEC-1"
out=$(NOW_ISO=2026-12-02T12:00:00+07:00 OUT_OF_WINDOW_REASON="hotfix SEC-1" bash "$script" time 2>&1) || true
check "in lý do ra log" grep -qF "hotfix SEC-1" <<<"$out"
check "lý do rỗng vẫn chặn" fails at 12:00 ""
check "lý do chỉ có khoảng trắng vẫn chặn" fails at 12:00 $' \t\n '
# lý do không được chèn lệnh cho GitHub Actions bằng cách xuống dòng
out=$(NOW_ISO=2026-12-02T12:00:00+07:00 OUT_OF_WINDOW_REASON=$'vá gấp\n::error::gia-mao' bash "$script" time 2>&1) || true
check "lý do bị gộp thành một dòng" fails grep -q '^::error::' <<<"$out"
summary=$(mktemp)
trap 'rm -f "$summary"' EXIT
NOW_ISO=2026-12-02T12:00:00+07:00 OUT_OF_WINDOW_REASON="hotfix SEC-1" GITHUB_STEP_SUMMARY=$summary \
  bash "$script" time >/dev/null 2>&1 || true
check "ghi lý do vào tóm tắt của lần chạy" grep -qF "hotfix SEC-1" "$summary"

tag() { bash "$script" tag "$1" >/dev/null 2>&1; }
check "v1.2.3 qua" tag v1.2.3
check "v10.0.12 qua" tag v10.0.12
for bad in v1.2 v1.2.3-rc1 1.2.3 'v1.2.3; rm' $'v1.2.3\nrm' ''; do
  check "tag ${bad@Q} bị từ chối" fails tag "$bad"
done

check "lệnh lạ bị từ chối" fails bash "$script" now

exit "$failed"
