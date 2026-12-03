#!/usr/bin/env bash
# systemd gọi khi sao lưu full hoặc differential thất bại hay quá giờ (OnFailure của tms-backup-*.service):
# đẩy TMS/Backup BackupFailed=1 lên CloudWatch để cảnh báo gửi thư (tab 8 § Giám sát và cảnh báo).
set -euo pipefail

tms=${ROOT:-}/opt/tms # ROOT chỉ kiểm thử mới đặt
env_value() { sed -n "s/^$1='\(.*\)'$/\1/p" "$tms/.env"; }
env=$(env_value TMS_ENV)
region=$(env_value AWS_REGION)
: "${env:?thiếu TMS_ENV trong .env}" "${region:?thiếu AWS_REGION trong .env}"

aws cloudwatch put-metric-data --region "$region" --namespace TMS/Backup \
  --metric-name BackupFailed --dimensions "Env=$env" --unit Count --value 1
