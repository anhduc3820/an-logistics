#!/usr/bin/env bash
# Điều kiện của triển khai chính thức (tab 8 § Triển khai chính thức).
#   bash deploy-window.sh tag vX.Y.Z   chỉ nhận đúng dạng tag phiên bản
#   bash deploy-window.sh time         chỉ cho chạy trong khung 22:00–05:00 giờ Việt Nam
# Vá lỗi nghiêm trọng ngoài khung: đặt OUT_OF_WINDOW_REASON, lý do được ghi vào log của lần chạy.
# NOW_ISO chỉ dùng cho kiểm thử.
set -euo pipefail

usage="cách dùng: deploy-window.sh tag vX.Y.Z | time"

case ${1:?$usage} in
  tag)
    if [[ ! ${2:-} =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
      echo "tag không đúng dạng vX.Y.Z" >&2
      exit 1
    fi
    ;;
  time)
    now=$(date -u -d "${NOW_ISO:-now}" +%s)
    # Việt Nam là UTC+7 quanh năm; tính thẳng để không phụ thuộc bảng múi giờ của máy chạy.
    local_time=$(date -u -d "@$((now + 7 * 3600))" +%H:%M)
    hour=$((10#${local_time%:*}))
    if [ "$hour" -ge 22 ] || [ "$hour" -lt 5 ]; then
      echo "trong khung 22:00–05:00 (bây giờ $local_time giờ Việt Nam)"
      exit 0
    fi
    # một dòng: lý do do người bấm nhập, không được thành lệnh của GitHub Actions
    reason=$(printf %s "${OUT_OF_WINDOW_REASON:-}" | tr '[:cntrl:]' ' ' | sed 's/^ *//; s/ *$//')
    if [ -z "$reason" ]; then
      echo "bây giờ là $local_time giờ Việt Nam: ngoài khung 22:00–05:00." >&2
      echo "Chờ đến khung, hoặc nếu vá lỗi nghiêm trọng thì chạy workflow_dispatch và điền out_of_window_reason." >&2
      exit 1
    fi
    note="Triển khai ngoài khung 22:00–05:00 lúc $local_time giờ Việt Nam, lý do: $reason"
    echo "$note"
    if [ -n "${GITHUB_STEP_SUMMARY:-}" ]; then echo "$note" >>"$GITHUB_STEP_SUMMARY"; fi
    ;;
  *)
    echo "$usage" >&2
    exit 1
    ;;
esac
