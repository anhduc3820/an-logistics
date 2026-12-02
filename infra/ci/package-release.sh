#!/usr/bin/env bash
# CI: đóng gói phát hành từ SPA đã build và infra/. Chạy ở gốc repo.
#   bash infra/ci/package-release.sh <mã commit> <tag ảnh tms-postgres> <thư mục ra>
# Ra: release.tgz, release.sha256, deploy.sh.
set -euo pipefail

sha=${1:?} db_tag=${2:?} out=${3:?}
stage=$(mktemp -d)
trap 'rm -rf "$stage"' EXIT

mkdir -p "$stage/web" "$stage/bin" "$out"
cp -R frontend/apps/admin/dist "$stage/web/admin"
cp -R frontend/apps/driver/dist "$stage/web/driver"
# bootstrap.sh và cấu hình agent đi cùng để máy mới (hay dựng lại) lấy đủ từ một gói
cp infra/compose.yaml infra/Caddyfile infra/bootstrap.sh infra/cloudwatch-agent.json "$stage/"
cp infra/bin/*.sh "$stage/bin/"
cp -R infra/systemd "$stage/systemd"
printf 'APP_TAG=%s\nDB_IMAGE_TAG=%s\n' "$sha" "$db_tag" >"$stage/VERSION"

tar -C "$stage" -czf "$out/release.tgz" .
(cd "$out" && sha256sum release.tgz >release.sha256)
cp infra/bin/deploy.sh "$out/deploy.sh"
