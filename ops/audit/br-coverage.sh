#!/usr/bin/env bash
# Đối chiếu BR-01…BR-30 (tab 2) với kiểm thử máy chủ (P17-T05): mỗi BR cần ít nhất một kiểm thử mang mã BRxx_ hoặc
# BRxx (tên phương thức hoặc lớp). In bảng số kiểm thử theo mã; thoát mã 1 nếu có BR không có kiểm thử nào.
# Ca đúng / ca vi phạm cần người đọc phân biệt: bảng chỉ liệt kê tên kiểm thử để rà.
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
TESTS="$ROOT/backend/src/test"
missing=0
printf '%-6s %-6s %s\n' BR tests "tên kiểm thử (tối đa 6)"
for i in $(seq -w 1 30); do
  code="BR$i"
  # phương thức dạng BR07_xxx hoặc tên lớp chứa BR07 ở đầu từ
  names=$(grep -rhoE "\b${code}[A-Za-z0-9_]*" "$TESTS" --include=*.java | sort -u || true)
  n=$(printf '%s' "$names" | grep -c . || true)
  printf '%-6s %-6s %s\n' "BR-$i" "$n" "$(printf '%s' "$names" | head -6 | tr '\n' ' ')"
  [[ "$n" -eq 0 ]] && missing=$((missing + 1))
done
echo "BR không có kiểm thử: $missing"
[[ "$missing" -eq 0 ]]
