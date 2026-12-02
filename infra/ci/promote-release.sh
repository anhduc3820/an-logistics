#!/usr/bin/env bash
# CI: đưa đúng gói phát hành đã chạy ở staging sang prod, không build lại (tab 8).
#   bash promote-release.sh fetch <mã commit> <bucket static staging> <thư mục>   tải, kiểm sha256 và hai ảnh
#   bash promote-release.sh publish <mã commit> <bucket static prod> <thư mục>    đưa lên bucket prod
set -euo pipefail

step=${1:?} sha=${2:?} bucket=${3:?} dir=${4:?}
files=(release.tgz release.sha256 deploy.sh)

die() {
  echo "promote-release: $*" >&2
  exit 1
}

case $step in
  fetch)
    mkdir -p "$dir"
    for file in "${files[@]}"; do
      aws s3 cp "s3://$bucket/releases/$sha/$file" "$dir/$file"
    done
    (cd "$dir" && sha256sum -c --status release.sha256) || die "release.tgz sai sha256"
    version=$(tar -xzOf "$dir/release.tgz" ./VERSION)
    grep -qxF "APP_TAG=$sha" <<<"$version" || die "gói không phải của commit $sha"
    db_tag=$(sed -n 's/^DB_IMAGE_TAG=//p' <<<"$version")
    [ -n "$db_tag" ] || die "VERSION thiếu DB_IMAGE_TAG"
    aws ecr describe-images --repository-name tms-app --image-ids "imageTag=$sha" >/dev/null ||
      die "ECR không có tms-app:$sha"
    aws ecr describe-images --repository-name tms-postgres --image-ids "imageTag=$db_tag" >/dev/null ||
      die "ECR không có tms-postgres:$db_tag"
    ;;
  publish)
    for file in "${files[@]}"; do
      aws s3 cp "$dir/$file" "s3://$bucket/releases/$sha/$file"
    done
    ;;
  *) die "bước lạ: $step" ;;
esac
