#!/usr/bin/env bash
# CI: chạy deploy.sh của một gói trên máy qua SSM Run Command, chờ và in kết quả.
#   bash ssm-deploy.sh <staging|prod> <mã commit> <id máy> <bucket static>
# Gói và deploy.sh đã nằm ở s3://<bucket>/releases/<mã>/.
set -euo pipefail

env=${1:?} sha=${2:?} instance=${3:?} bucket=${4:?}
: "${AWS_REGION:?}"

parameters=$(jq -n --arg env "$env" --arg sha "$sha" --arg bucket "$bucket" --arg region "$AWS_REGION" '{
  commands: [
    "set -eu",
    "dir=$(mktemp -d)",
    "aws s3 cp --region \($region) s3://\($bucket)/releases/\($sha)/deploy.sh \"$dir/deploy.sh\"",
    "AWS_REGION=\($region) bash \"$dir/deploy.sh\" \($env) \($sha)"
  ],
  executionTimeout: ["900"]
}')

command_id=$(aws ssm send-command --instance-ids "$instance" --document-name AWS-RunShellScript \
  --comment "deploy $sha" --parameters "$parameters" --query Command.CommandId --output text)
echo "lệnh SSM: $command_id"

status=Pending
for _ in $(seq 1 120); do
  sleep "${POLL_SECONDS:-10}"
  # ngay sau send-command, kết quả có thể chưa tra được
  status=$(aws ssm get-command-invocation --command-id "$command_id" --instance-id "$instance" \
    --query Status --output text 2>/dev/null) || status=Pending
  case $status in
    Success | Failed | Cancelled | TimedOut) break ;;
  esac
done

for field in StandardOutputContent StandardErrorContent; do
  aws ssm get-command-invocation --command-id "$command_id" --instance-id "$instance" \
    --query "$field" --output text || true
done
echo "kết quả: $status"
[ "$status" = Success ]
