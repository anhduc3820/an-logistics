#!/usr/bin/env bash
# Khôi phục thử trên một máy EC2 tạm (tab 8 § Sao lưu và khôi phục; docs/runbooks/restore.md).
#   bash ops/restore-check/restore-check.sh --env staging|prod --yes
#        [--region ap-southeast-1] [--db-tag <tag tms-postgres>] [--out <thư mục báo cáo>] [--dry-run]
# Chạy bằng quyền AWS của chủ dự án (nên dùng AWS CloudShell). Tốn tiền. Máy tạm luôn bị huỷ khi script kết thúc.
set -euo pipefail
export MSYS_NO_PATHCONV=1 # Git Bash: đừng đổi /tms/... thành đường dẫn Windows

repo=$(cd "$(dirname "$0")/../.." && pwd)
env='' region=ap-southeast-1 db_tag='' out=. yes='' dry=''
usage="cách dùng: restore-check.sh --env staging|prod --yes [--region R] [--db-tag T] [--out DIR] [--dry-run]"
die() {
  echo "restore-check: $*" >&2
  exit 1
}
while [ $# -gt 0 ]; do
  case $1 in
    --env) env=${2:?$usage} && shift 2 ;;
    --region) region=${2:?$usage} && shift 2 ;;
    --db-tag) db_tag=${2:?$usage} && shift 2 ;;
    --out) out=${2:?$usage} && shift 2 ;;
    --yes) yes=1 && shift ;;
    --dry-run) dry=1 && shift ;;
    *) die "$usage" ;;
  esac
done
case $env in
  staging | prod) ;;
  *) die "$usage" ;;
esac
export AWS_REGION=$region AWS_DEFAULT_REGION=$region AWS_PAGER=

steps=("dựng máy" "bootstrap" "kéo ảnh" "pgbackrest restore" "khởi động" "kiểm truy vấn" "huỷ máy")
if [ -n "$dry" ]; then
  echo "Sẽ khôi phục thử bản sao lưu của $env ($region) theo các bước:"
  printf ' - %s\n' "${steps[@]}"
  exit 0
fi
if [ -z "$yes" ]; then
  die "việc này tốn tiền (một t4g.medium và ổ 60 GB trong khoảng một giờ). Thêm --yes để chạy."
fi

param() {
  aws ssm get-parameter --name "/tms/$env/config/$1" --query Parameter.Value --output text
}
registry=$(param ecr-registry)
bucket=$(param bucket-backups)
if [ -z "$db_tag" ]; then
  db_tag=$(aws ecr describe-images --repository-name tms-postgres \
    --query 'sort_by(imageDetails, &imagePushedAt)[-1].imageTags[0]' --output text)
fi
subnet=$(aws ec2 describe-subnets --filters "Name=tag:Name,Values=tms-$env-public" \
  --query 'Subnets[0].SubnetId' --output text)
group=$(aws ec2 describe-security-groups --filters "Name=group-name,Values=tms-$env-app" \
  --query 'SecurityGroups[0].GroupId' --output text)
for value in "$registry" "$bucket" "$db_tag" "$subnet" "$group"; do
  if [ -z "$value" ] || [ "$value" = None ]; then die "không đọc được cấu hình của $env"; fi
done

instance=
terminate() {
  if [ -z "$instance" ]; then return 0; fi
  echo "== huỷ máy $instance"
  if aws ec2 terminate-instances --instance-ids "$instance" >/dev/null; then
    instance=
  else
    echo "KHÔNG huỷ được $instance, hãy huỷ bằng tay" >&2
    return 1 # giữ instance để trap EXIT thử lại
  fi
}
trap terminate EXIT
trap 'exit 130' INT TERM

timings=()
started=$(date +%s)
mark=$started
lap() {
  local now
  now=$(date +%s)
  timings+=("$1|$((now - mark))")
  mark=$now
}

echo "== dựng máy"
instance=$(aws ec2 run-instances \
  --image-id resolve:ssm:/aws/service/ami-amazon-linux-latest/al2023-ami-kernel-default-arm64 \
  --instance-type t4g.medium --count 1 \
  --subnet-id "$subnet" --security-group-ids "$group" --associate-public-ip-address \
  --iam-instance-profile "Name=tms-$env-restore-check" \
  --metadata-options HttpTokens=required,HttpPutResponseHopLimit=2 \
  --block-device-mappings 'DeviceName=/dev/xvda,Ebs={VolumeSize=60,VolumeType=gp3,Encrypted=true,DeleteOnTermination=true}' \
  --instance-initiated-shutdown-behavior terminate \
  --user-data $'#!/bin/sh\nshutdown -h +240' \
  --tag-specifications \
  "ResourceType=instance,Tags=[{Key=Name,Value=tms-$env-restore-check},{Key=purpose,Value=restore-check}]" \
  "ResourceType=volume,Tags=[{Key=Name,Value=tms-$env-restore-check},{Key=purpose,Value=restore-check}]" \
  --query 'Instances[0].InstanceId' --output text)
aws ec2 wait instance-running --instance-ids "$instance"
online=
for _ in $(seq 1 60); do
  online=$(aws ssm describe-instance-information --filters "Key=InstanceIds,Values=$instance" \
    --query 'InstanceInformationList[0].PingStatus' --output text)
  if [ "$online" = Online ]; then break; fi
  sleep "${POLL_SECONDS:-10}"
done
[ "$online" = Online ] || die "máy tạm không Online trên SSM"
lap "dựng máy"

# remote <script>: chạy trên máy tạm qua SSM, in kết quả, lỗi nếu script lỗi
remote() {
  local encoded id status=Pending
  encoded=$(printf 'set -euo pipefail\n%s\n' "$1" | base64 | tr -d '\n')
  # script phải chạy từ file: docker compose run/exec giữ stdin, đọc script qua stdin thì nuốt mất lệnh sau
  id=$(aws ssm send-command --instance-ids "$instance" --document-name AWS-RunShellScript \
    --parameters "{\"commands\":[\"echo $encoded | base64 -d >/tmp/restore-step.sh && bash /tmp/restore-step.sh </dev/null\"],\"executionTimeout\":[\"7200\"]}" \
    --query Command.CommandId --output text)
  for _ in $(seq 1 730); do
    sleep "${POLL_SECONDS:-10}"
    status=$(aws ssm get-command-invocation --command-id "$id" --instance-id "$instance" \
      --query Status --output text 2>/dev/null) || status=Pending
    case $status in
      Success | Failed | Cancelled | TimedOut) break ;;
    esac
  done
  for field in StandardOutputContent StandardErrorContent; do
    aws ssm get-command-invocation --command-id "$id" --instance-id "$instance" \
      --query "$field" --output text || true
  done
  [ "$status" = Success ] || die "bước trên máy tạm kết thúc với trạng thái $status"
}

# send <file trong repo>: lệnh chép file đó vào /opt/restore-check
send() {
  printf 'echo %s | base64 -d >/opt/restore-check/%s\n' "$(base64 <"$repo/$1" | tr -d '\n')" "${1##*/}"
}

echo "== bootstrap"
remote "mkdir -p /opt/restore-check
$(send infra/bootstrap.sh)
$(send infra/compose.yaml)
$(send ops/restore-check/compose.override.yaml)
TMS_ENV=$env AWS_REGION=$region ECR_REGISTRY=$registry SKIP_CLOUDWATCH_AGENT=1 bash /opt/restore-check/bootstrap.sh"
lap "bootstrap"

# các biến không dùng tới vẫn phải có vì compose đọc cả file; mật khẩu thật nằm trong dữ liệu khôi phục
prelude="cd /opt/restore-check
export DOCKER_CONFIG=/root/.docker
c() { docker compose --progress quiet -p restore-check -f compose.yaml -f compose.override.yaml --env-file .env \"\$@\"; }"

echo "== kéo ảnh"
remote "$prelude
cat >.env <<ENV
TMS_ENV=$env
TMS_DOMAIN=restore-check.invalid
AWS_REGION=$region
ECR=$registry
APP_TAG=none
DB_IMAGE_TAG=$db_tag
DB_URL=jdbc:postgresql://db:5432/tms
DB_APP_PASSWORD=unused
DB_OWNER_PASSWORD=unused
POSTGRES_PASSWORD=unused
TMS_READONLY_PASSWORD=unused
REDIS_PASSWORD=unused
S3_BUCKET_PROOFS=unused
S3_BUCKET_STATIC=unused
S3_BUCKET_BACKUPS=$bucket
ENV
c pull db"
lap "kéo ảnh"

echo "== pgbackrest restore"
remote "$prelude
c run --rm --no-deps -T --entrypoint install db -d -o postgres -g postgres -m 0700 /var/lib/postgresql/18/docker
c run --rm --no-deps -T -u postgres --entrypoint pgbackrest db --stanza=tms restore"
lap "pgbackrest restore"

echo "== khởi động"
remote "$prelude
c up -d --no-deps db
recovering=
for _ in \$(seq 1 360); do
  recovering=\$(c exec -T -u postgres db psql -X -A -t -d tms -c 'select pg_is_in_recovery()' 2>/dev/null) || recovering=
  if [ \"\$recovering\" = f ]; then exit 0; fi
  sleep 10
done
c logs --tail 50 db
exit 1"
lap "khởi động"

echo "== kiểm truy vấn"
remote "$prelude
c exec -T -u postgres db psql -X -v ON_ERROR_STOP=1 -d tms \\
  -c 'select pg_last_xact_replay_timestamp() as du_lieu_moi_nhat' \\
  -c 'select count(*) as audit_log from audit.audit_log' \\
  -c 'select version, installed_on from shared.flyway_schema_history order by installed_rank desc limit 1' \\
  -c \"select schemaname, count(*) as bang from pg_tables where schemaname not in ('pg_catalog', 'information_schema') group by 1 order by 1\""
lap "kiểm truy vấn"

terminate
lap "huỷ máy"

total=$((mark - started))
verdict=$([ "$total" -le 14400 ] && echo đạt || echo "không đạt")
echo
echo "| Bước | Giây |"
echo "| --- | --- |"
json=
for entry in "${timings[@]}"; do
  echo "| ${entry%|*} | ${entry#*|} |"
  json+="${json:+, }{\"step\": \"${entry%|*}\", \"seconds\": ${entry#*|}}"
done
echo "Tổng $((total / 60)) phút; RTO 4 giờ: $verdict."
report=$out/restore-check-$(date +%F).json
printf '{"date": "%s", "env": "%s", "dbImageTag": "%s", "totalSeconds": %s, "steps": [%s]}\n' \
  "$(date +%F)" "$env" "$db_tag" "$total" "$json" >"$report"
echo "báo cáo: $report"
