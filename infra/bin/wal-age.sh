#!/usr/bin/env bash
# Đẩy tuổi của bản WAL đã đẩy gần nhất (giây) lên CloudWatch: TMS/Backup WalArchiveAgeSeconds.
# Cảnh báo "đẩy WAL lỗi hoặc chưa đẩy" (tab 8) đọc số này. Không biết thì không đẩy gì và thoát lỗi:
# thiếu dữ liệu cũng là vượt ngưỡng.
set -euo pipefail

tms=${ROOT:-}/opt/tms # ROOT chỉ kiểm thử mới đặt
env_value() { sed -n "s/^$1='\(.*\)'$/\1/p" "$tms/.env"; }
env=$(env_value TMS_ENV)
region=$(env_value AWS_REGION)
: "${env:?thiếu TMS_ENV trong .env}" "${region:?thiếu AWS_REGION trong .env}"

age=$(docker compose --progress quiet --project-directory "$tms" -f "$tms/compose.yaml" --env-file "$tms/.env" \
  exec -T -u postgres db psql -X -A -t -d tms \
  -c 'select floor(extract(epoch from now() - last_archived_time))::bigint from pg_stat_archiver')
if ! [[ $age =~ ^[0-9]+$ ]]; then
  echo "wal-age: chưa có bản WAL nào được đẩy" >&2
  exit 1
fi

aws cloudwatch put-metric-data --region "$region" --namespace TMS/Backup \
  --metric-name WalArchiveAgeSeconds --dimensions "Env=$env" --unit Seconds --value "$age"
