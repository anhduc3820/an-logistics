#!/usr/bin/env bash
# CI: snapshot ổ đĩa máy prod trước khi triển khai, rồi giữ 14 bản gần nhất (tab 8 § Sao lưu, Đ-33).
# Bản hằng ngày do Data Lifecycle Manager quản; ở đây chỉ đụng bản mang Snapshot=pre-deploy.
#   bash infra/ci/pre-deploy-snapshot.sh vX.Y.Z
set -euo pipefail

tag=${1:?cách dùng: pre-deploy-snapshot.sh vX.Y.Z}
keep=14

volumes=$(aws ec2 describe-instances \
  --filters Name=tag:env,Values=prod Name=tag:Name,Values=tms-prod Name=instance-state-name,Values=running \
  --query 'Reservations[].Instances[].BlockDeviceMappings[].Ebs.VolumeId' --output text)
read -ra volume <<<"$volumes"
if [ "${#volume[@]}" != 1 ]; then
  echo "pre-deploy-snapshot: cần đúng một ổ của máy tms-prod đang chạy, thấy ${#volume[@]}" >&2
  exit 1
fi

# Không chờ chụp xong: snapshot giữ trạng thái ổ tại lúc gọi.
id=$(aws ec2 create-snapshot --volume-id "${volume[0]}" --description "truoc khi trien khai $tag" \
  --tag-specifications "ResourceType=snapshot,Tags=[{Key=Name,Value=tms-prod-pre-deploy},{Key=Snapshot,Value=pre-deploy},{Key=env,Value=prod},{Key=Release,Value=$tag}]" \
  --query SnapshotId --output text)
echo "snapshot trước triển khai: $id"

old=$(aws ec2 describe-snapshots --owner-ids self \
  --filters Name=tag:Snapshot,Values=pre-deploy Name=tag:env,Values=prod \
  --query "reverse(sort_by(Snapshots, &StartTime))[$keep:].SnapshotId" --output text)
for snapshot in $old; do
  if [ "$snapshot" = None ]; then continue; fi
  # dọn không được (ví dụ bản đang được AMI dùng) thì báo, không chặn lần triển khai hay quay lại
  if aws ec2 delete-snapshot --snapshot-id "$snapshot"; then
    echo "đã xoá bản cũ $snapshot"
  else
    echo "::warning::không xoá được snapshot $snapshot"
  fi
done
