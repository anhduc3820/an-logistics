#!/usr/bin/env bash
# infra/ci của triển khai chính thức: điều kiện của tag, gói phát hành từ staging, snapshot (aws, gh giả).
# shellcheck disable=SC2329,SC2016 # hàm gọi qua check; nội dung lệnh giả chỉ mở rộng khi nó chạy
set -euo pipefail

tests=$(cd "$(dirname "$0")" && pwd)
ci=$(dirname "$tests")/ci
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

bin=$work/bin
mkdir -p "$bin"
cat >"$bin/gh" <<'EOF'
#!/usr/bin/env bash
echo "gh $*" >>"$LOG"
case $2 in
  */environments/production) [ "$REVIEWERS" != missing ] && echo "$REVIEWERS" ;;
  */commits/tags/*) echo 1111111111111111111111111111111111111111 ;;
  */workflows/main.yml/runs*) echo "$RUNS" ;;
  */actions/runs/*/jobs) case $2 in */7/jobs) echo 1 ;; *) echo 0 ;; esac ;;
esac
EOF
cat >"$bin/aws" <<'EOF'
#!/usr/bin/env bash
echo "aws $*" >>"$LOG"
case "$1 $2" in
  "s3 cp") case $3 in s3://*) cp "$FAKE_S3/${3##*/}" "$4" ;; esac ;;
  "ecr describe-images") [[ "$*" != *"${MISSING_IMAGE:-khong-co}"* ]] ;;
  "ec2 describe-instances") echo "$VOLUMES" ;;
  "ec2 create-snapshot") echo snap-new ;;
  "ec2 describe-snapshots") echo "$OLD" ;;
  "ec2 delete-snapshot") [[ "$*" != *"${STUCK:-khong-co}"* ]] ;;
esac
EOF
chmod +x "$bin"/*
export PATH="$bin:$PATH" LOG=$work/log GITHUB_REPOSITORY=owner/repo
sha=1111111111111111111111111111111111111111

# --- verify-release.sh
verify() {
  : >"$LOG"
  bash "$ci/verify-release.sh" "$@" 2>"$work/err"
}
export REVIEWERS=1 RUNS=$'5\n7'
check "tag đã chạy ở staging thì cho, in mã commit" test "$(verify v1.2.3)" = $sha
check "chỉ tính lần chạy của nhánh master" logged "runs?head_sha=$sha&branch=master&event=push"
check "tag sai dạng bị từ chối" fails verify 1.2.3
check "tag sai dạng thì không gọi API" not_logged "gh "
RUNS=5
check "job staging không thành công thì chặn" fails verify v1.2.3
RUNS=''
check "chưa chạy staging thì chặn" fails verify v1.2.3
RUNS=7 REVIEWERS=0
check "môi trường production không có người duyệt thì chặn" fails verify v1.2.3
REVIEWERS=missing
check "chưa có môi trường production thì chặn" fails verify v1.2.3

# --- promote-release.sh
export FAKE_S3=$work/s3
mkdir -p "$FAKE_S3" "$work/bundle"
printf 'APP_TAG=%s\nDB_IMAGE_TAG=18-3.6-abc\n' $sha >"$work/bundle/VERSION"
tar -C "$work/bundle" -czf "$FAKE_S3/release.tgz" ./VERSION
(cd "$FAKE_S3" && sha256sum release.tgz >release.sha256)
echo deploy >"$FAKE_S3/deploy.sh"
promote() {
  : >"$LOG"
  bash "$ci/promote-release.sh" "$@"
}
check "tải và kiểm gói của staging" promote fetch $sha ex-staging "$work/dl"
check "tải đúng chỗ" logged "s3 cp s3://ex-staging/releases/$sha/release.tgz"
check "kiểm ảnh ứng dụng" logged "--repository-name tms-app --image-ids imageTag=$sha"
check "kiểm ảnh cơ sở dữ liệu theo VERSION" logged "--repository-name tms-postgres --image-ids imageTag=18-3.6-abc"
check "đưa lên bucket prod" promote publish $sha ex-prod "$work/dl"
for file in release.tgz release.sha256 deploy.sh; do
  check "đưa $file" logged "s3://ex-prod/releases/$sha/$file"
done
MISSING_IMAGE=tms-postgres
export MISSING_IMAGE
check "thiếu ảnh thì dừng" fails promote fetch $sha ex-staging "$work/dl2"
unset MISSING_IMAGE
check "VERSION của commit khác thì dừng" fails promote fetch 2222222222222222222222222222222222222222 ex-staging "$work/dl3"
echo hong >>"$FAKE_S3/release.tgz"
check "sai sha256 thì dừng" fails promote fetch $sha ex-staging "$work/dl4"

# --- pre-deploy-snapshot.sh
snapshot() {
  : >"$LOG"
  bash "$ci/pre-deploy-snapshot.sh" v1.2.3 >/dev/null
}
export VOLUMES=vol-1 OLD=$'snap-old1\tsnap-old2'
check "chụp snapshot" snapshot
check "đúng ổ của máy prod" logged "create-snapshot --volume-id vol-1"
check "gắn tag ngay lúc tạo" logged "{Key=Snapshot,Value=pre-deploy},{Key=env,Value=prod},{Key=Release,Value=v1.2.3}"
check "chỉ liệt kê bản trước triển khai của prod" logged "Name=tag:Snapshot,Values=pre-deploy Name=tag:env,Values=prod"
check "giữ 14 bản mới nhất" logged "reverse(sort_by(Snapshots, &StartTime))[14:].SnapshotId"
check "xoá bản cũ" logged "delete-snapshot --snapshot-id snap-old2"
export STUCK=snap-old1
check "một bản cũ không xoá được thì vẫn triển khai tiếp" snapshot
check "vẫn xoá các bản còn lại" logged "delete-snapshot --snapshot-id snap-old2"
unset STUCK
OLD=''
check "không có bản cũ thì không xoá" snapshot
check "không gọi delete" not_logged "delete-snapshot"
VOLUMES=''
check "không thấy máy prod thì dừng" fails snapshot
check "không chụp gì" not_logged "create-snapshot"
VOLUMES=$'vol-1\tvol-2'
check "nhiều ổ thì dừng" fails snapshot

exit "$failed"
