#!/usr/bin/env bash
# Chạy infra/bootstrap.sh với lệnh giả và ROOT tạm: không cần máy AWS, không đụng hệ thống thật.
# SC2329: hàm gọi gián tiếp qua check. SC2016: nội dung lệnh giả chỉ mở rộng khi nó chạy.
# shellcheck disable=SC2329,SC2016
set -euo pipefail

tests=$(cd "$(dirname "$0")" && pwd)
infra=$(dirname "$tests")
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
logged() { grep -qF -- "$1" "$LOG"; }
not_logged() { ! logged "$1"; }
fails() { ! "$@" >/dev/null 2>&1; }
count() { test "$(grep -cF -- "$2" "$1")" = "$3"; }

# --- lệnh giả: ghi lại lời gọi
bin=$work/bin
mkdir -p "$bin"
stub() {
  printf '#!/usr/bin/env bash\necho "%s $*" >>"$LOG"\n%s\n' "$1" "${2:-}" >"$bin/$1"
  chmod +x "$bin/$1"
}
stub dnf
stub systemctl
stub docker
stub mkswap
stub swapon
stub curl 'while [ $# -gt 0 ]; do if [ "$1" = -o ]; then echo "#!/bin/sh" >"$2"; fi; shift; done'
stub dd 'for a in "$@"; do case $a in of=*) : >"${a#of=}" ;; esac; done'
stub sha256sum 'cat >/dev/null; [ "${FAKE_SHA_OK:-1}" = 1 ]'
stub aws 'echo 123456789012.dkr.ecr.ap-southeast-1.amazonaws.com'

new_root() {
  ROOT=$work/$1
  LOG=$work/$1.log
  export ROOT LOG
  mkdir -p "$ROOT/etc" "$ROOT/opt/aws/amazon-cloudwatch-agent/bin"
  : >"$ROOT/etc/fstab"
  : >"$LOG"
  printf '#!/usr/bin/env bash\necho "agent-ctl $*" >>"$LOG"\n' >"$ROOT/opt/aws/amazon-cloudwatch-agent/bin/amazon-cloudwatch-agent-ctl"
  chmod +x "$ROOT/opt/aws/amazon-cloudwatch-agent/bin/amazon-cloudwatch-agent-ctl"
}
bootstrap() { PATH="$bin:$PATH" bash "$infra/bootstrap.sh"; }

new_root none
check "thiếu TMS_ENV thì dừng" fails env -u TMS_ENV PATH="$bin:$PATH" bash "$infra/bootstrap.sh"
check "TMS_ENV lạ thì dừng" fails env TMS_ENV=dev PATH="$bin:$PATH" bash "$infra/bootstrap.sh"
check "dừng trước khi cài gì" not_logged "dnf"

export TMS_ENV=staging
new_root staging
check "chạy được ở staging" bootstrap
check "cài docker, agent, ECR helper" logged "dnf install -y docker amazon-cloudwatch-agent amazon-ecr-credential-helper"
check "tải Compose ARM64 đúng bản" logged "releases/download/v5.8.0/docker-compose-linux-aarch64"
check "cài plugin Compose" test -x "$ROOT/usr/local/lib/docker/cli-plugins/docker-compose"
check "bật docker" logged "systemctl enable --now docker"
check "thư mục /opt/tms" test -d "$ROOT/opt/tms/bin" -a -d "$ROOT/opt/tms/web"
check "đăng nhập ECR bằng vai trò máy" grep -qF '"123456789012.dkr.ecr.ap-southeast-1.amazonaws.com":"ecr-login"' "$ROOT/root/.docker/config.json"
check "cấu hình CloudWatch agent" test -s "$ROOT/opt/aws/amazon-cloudwatch-agent/etc/tms.json"
check "khởi động CloudWatch agent" logged "agent-ctl -a fetch-config -m ec2 -s -c file:"
check "staging có swap 2 GB" logged "count=2048"
check "swap ghi vào fstab" count "$ROOT/etc/fstab" "/swapfile none swap" 1
check "kéo sẵn Caddy" logged "docker pull caddy:"
check "kéo sẵn Redis" logged "docker pull redis:"
check "không biết tag thì chưa kéo tms-postgres" not_logged "tms-postgres"

: >"$LOG"
check "chạy lại được" bootstrap
check "lần hai không tải lại Compose" not_logged "docker-compose-linux"
check "lần hai không tạo lại swap" not_logged "count=2048"
check "fstab không lặp dòng" count "$ROOT/etc/fstab" "/swapfile none swap" 1

new_root prod
export TMS_ENV=prod
check "chạy được ở prod" env DB_IMAGE_TAG=18-3.6-abc123 PATH="$bin:$PATH" bash "$infra/bootstrap.sh"
check "prod không tạo swap" not_logged "count=2048"
check "có tag thì kéo tms-postgres" logged "docker pull 123456789012.dkr.ecr.ap-southeast-1.amazonaws.com/tms-postgres:18-3.6-abc123"

new_root badsum
check "sai sha256 thì dừng" fails env FAKE_SHA_OK=0 PATH="$bin:$PATH" bash "$infra/bootstrap.sh"
check "sai sha256 thì không cài plugin" test ! -e "$ROOT/usr/local/lib/docker/cli-plugins/docker-compose"

# máy khôi phục thử: vai trò không đọc được SSM và không gửi được số đo
new_root restore
check "chạy được trên máy khôi phục thử" env ECR_REGISTRY=registry.example SKIP_CLOUDWATCH_AGENT=1 PATH="$bin:$PATH" bash "$infra/bootstrap.sh"
check "không đọc SSM" not_logged "aws ssm"
check "không bật CloudWatch agent" not_logged "agent-ctl"
check "đăng nhập đúng kho ảnh được đưa vào" grep -qF '"registry.example":"ecr-login"' "$ROOT/root/.docker/config.json"

# ảnh kéo sẵn phải đúng ảnh compose.yaml dùng
new_root images
bootstrap >/dev/null 2>&1 || true
for name in caddy redis; do
  image=$(sed -n "s/^    image: \\($name:[^ ]*\\).*/\\1/p" "$infra/compose.yaml")
  check "kéo đúng ảnh $name của compose.yaml" logged "docker pull ${image:-khong-co}"
done
version_of() { sed -n 's/^[a-z_]*version=\(v[0-9.]*\).*/\1/p' "$1"; }
check "CI cài cùng bản Compose với máy chủ" test "$(version_of "$infra/bootstrap.sh")" = "$(version_of "$tests/install-compose.sh")"
check "cloudwatch-agent.json hợp lệ" python -c 'import json,sys; m=json.load(open(sys.argv[1]))["metrics"]["metrics_collected"]; assert "mem" in m and "disk" in m' "$infra/cloudwatch-agent.json"

exit "$failed"
