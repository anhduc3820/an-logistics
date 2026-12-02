#!/usr/bin/env bash
# ops/restore-check với aws giả: thứ tự bước, thời gian từng bước, không bao giờ để lại máy tạm.
# shellcheck disable=SC2329,SC2016 # hàm gọi qua check; nội dung lệnh giả chỉ mở rộng khi nó chạy
set -euo pipefail

tests=$(cd "$(dirname "$0")" && pwd)
repo=$(dirname "$(dirname "$tests")")
script=$repo/ops/restore-check/restore-check.sh
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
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
logged() { grep -qF -- "$1" "$LOG"; }
not_logged() { ! logged "$1"; }
sent() { grep -qF -- "$1" "$SENT"; }

bin=$work/bin
mkdir -p "$bin"
cat >"$bin/aws" <<'EOF'
#!/usr/bin/env bash
echo "aws $*" >>"$LOG"
case "$*" in
  *"config/ecr-registry"*) echo 123456789012.dkr.ecr.ap-southeast-1.amazonaws.com ;;
  *"config/bucket-backups"*) echo ex-staging-backups ;;
  "ecr describe-images"*) echo 18-3.6-abc ;;
  "ec2 describe-subnets"*) echo subnet-1 ;;
  "ec2 describe-security-groups"*) echo sg-1 ;;
  "ec2 run-instances"*) echo i-restore ;;
  "ec2 terminate-instances"*) [ -z "${FAKE_STUCK:-}" ] ;;
  "ssm describe-instance-information"*) echo Online ;;
  "ssm send-command"*)
    n=$(($(cat "$COUNT") + 1))
    echo $n >"$COUNT"
    # ghi lại lệnh gửi lên máy và nội dung script trong đó
    command=$(sed -n 's/.*"commands":\["\([^"]*\)"\].*/\1/p' <<<"$*")
    echo "$command" >>"$COMMANDS"
    sed -n 's/^echo \([A-Za-z0-9+/=]*\) .*/\1/p' <<<"$command" | base64 -d >>"$SENT"
    echo cmd-$n
    ;;
  *"--query Status"*)
    if [ "$(cat "$COUNT")" = "${FAIL_COMMAND:-0}" ]; then echo Failed; else echo Success; fi
    ;;
  *"ssm get-command-invocation"*) echo output ;;
esac
EOF
chmod +x "$bin/aws"
export PATH="$bin:$PATH" LOG=$work/log SENT=$work/sent COUNT=$work/count COMMANDS=$work/commands POLL_SECONDS=0

run() {
  : >"$LOG"
  : >"$SENT"
  : >"$COMMANDS"
  echo 0 >"$COUNT"
  bash "$script" --out "$work" "$@" >"$work/out" 2>&1
}

check "thiếu --env thì dừng" fails run --yes
check "môi trường lạ bị từ chối" fails run --env dev --yes
check "thiếu --yes thì không tạo gì" fails run --env staging
check "cảnh báo tốn tiền" grep -qi "tốn tiền" "$work/out"
check "chưa gọi AWS" not_logged "aws "
check "--dry-run chạy được không cần --yes" run --env staging --dry-run
check "--dry-run không tạo máy" not_logged "run-instances"
for step in "dựng máy" "bootstrap" "kéo ảnh" "pgbackrest restore" "khởi động" "kiểm truy vấn" "huỷ máy"; do
  check "--dry-run nêu bước $step" grep -qF "$step" "$work/out"
done

check "chạy đủ" run --env staging --yes
for step in "dựng máy" "bootstrap" "kéo ảnh" "pgbackrest restore" "khởi động" "kiểm truy vấn"; do
  check "thời gian bước $step" grep -qE "^\| $step \| [0-9]+ \|" "$work/out"
done
check "so với RTO 4 giờ" grep -qF "RTO 4 giờ" "$work/out"
report=$(ls "$work"/restore-check-*.json)
check "ghi báo cáo JSON" grep -qF '"env": "staging"' "$report"
check "máy tạm dùng vai trò restore-check" logged "--iam-instance-profile Name=tms-staging-restore-check"
check "IMDSv2" logged "HttpTokens=required,HttpPutResponseHopLimit=2"
check "tự huỷ nếu người chạy mất kết nối" logged "--instance-initiated-shutdown-behavior terminate"
check "máy tạm không mang tag env" fails grep -E 'run-instances.*Key=env,' "$LOG"
check "bootstrap không đọc SSM và không bật agent" sent "SKIP_CLOUDWATCH_AGENT=1"
check "bootstrap nhận kho ảnh từ ngoài" sent "ECR_REGISTRY=123456789012.dkr.ecr.ap-southeast-1.amazonaws.com"
check "khôi phục bằng người dùng postgres" sent "-u postgres --entrypoint pgbackrest db --stanza=tms restore"
check "đếm audit_log" sent "audit.audit_log"
check "đọc phiên bản Flyway" sent "shared.flyway_schema_history"
check "huỷ máy sau cùng" logged "ec2 terminate-instances --instance-ids i-restore"

# docker compose run/exec giữ stdin: script trên máy tạm không được đọc từ stdin, nếu không lệnh sau bị nuốt.
# Chạy đúng lệnh của bước khôi phục với docker giả đọc hết stdin.
mkdir -p "$work/machine/bin"
printf '#!/usr/bin/env bash\necho "docker $*" >>"%s"\ncat >/dev/null\n' "$work/machine/log" >"$work/machine/bin/docker"
chmod +x "$work/machine/bin/docker"
command=$(sed -n 3p "$COMMANDS") # bootstrap, kéo ảnh, rồi khôi phục
encoded=$(sed -n 's/^echo \([A-Za-z0-9+/=]*\) .*/\1/p' <<<"$command")
local_script=$(base64 -d <<<"$encoded" | sed "s#/opt/restore-check#$work/machine#" | base64 | tr -d '\n')
PATH="$work/machine/bin:$PATH" bash -c "${command/"$encoded"/$local_script}" >/dev/null 2>&1 || true
check "lệnh khôi phục thật sự chạy" grep -qF "db --stanza=tms restore" "$work/machine/log"

export FAIL_COMMAND=3
check "một bước hỏng thì lỗi" fails run --env staging --yes
check "hỏng vẫn huỷ máy" logged "ec2 terminate-instances --instance-ids i-restore"
check "không chạy bước sau bước hỏng" test "$(cat "$COUNT")" = 3
unset FAIL_COMMAND
export FAKE_STUCK=1
check "không huỷ được máy thì báo lỗi" fails run --env staging --yes
check "thử huỷ lại khi thoát" test "$(grep -c 'ec2 terminate-instances' "$LOG")" = 2
check "nhắc huỷ bằng tay" grep -qF "huỷ bằng tay" "$work/out"
unset FAKE_STUCK

# chồng cấu hình: không bao giờ ghi vào kho sao lưu thật
override=$repo/ops/restore-check/compose.override.yaml
check "tắt đẩy WAL trên bản khôi phục thử" grep -qF -- "- archive_mode=off" "$override"

exit "$failed"
