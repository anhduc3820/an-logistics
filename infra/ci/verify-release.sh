#!/usr/bin/env bash
# CI: tag được triển khai chính thức khi commit của nó đã triển khai staging thành công và môi trường
# "production" có người duyệt. In mã commit của tag ra stdout.
#   GH_TOKEN=… GITHUB_REPOSITORY=<chủ/kho> bash infra/ci/verify-release.sh vX.Y.Z
set -euo pipefail

tag=${1:?cách dùng: verify-release.sh vX.Y.Z}
repo=repos/${GITHUB_REPOSITORY:?}
bash "$(dirname "$0")/../bin/deploy-window.sh" tag "$tag"

die() {
  echo "verify-release: $*" >&2
  exit 1
}

# Không có luật này thì GitHub tự tạo môi trường và chạy thẳng, không dừng chờ ai duyệt.
reviewers=$(gh api "$repo/environments/production" \
  --jq '[.protection_rules[]? | select(.type == "required_reviewers")] | length') ||
  die "chưa có môi trường production (docs/runbooks/deploy.md)"
[ "$reviewers" != 0 ] || die "môi trường production chưa đặt người duyệt (docs/runbooks/deploy.md)"

sha=$(gh api "$repo/commits/tags/$tag" --jq .sha)
[[ $sha =~ ^[0-9a-f]{40}$ ]] || die "không đọc được commit của $tag"

runs=$(gh api "$repo/actions/workflows/main.yml/runs?head_sha=$sha&branch=master&event=push" \
  --jq '.workflow_runs[].id')
for run in $runs; do
  # lần chạy bị bỏ qua cũng mang mã commit: phải là chính job triển khai thành công
  deployed=$(gh api "$repo/actions/runs/$run/jobs" \
    --jq '[.jobs[] | select(.name == "deploy-staging" and .conclusion == "success")] | length')
  if [ "$deployed" != 0 ]; then
    echo "$sha"
    exit 0
  fi
done
die "$tag ($sha) chưa triển khai staging thành công"
