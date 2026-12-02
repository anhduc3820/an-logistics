#!/usr/bin/env bash
# Dựng máy EC2 Amazon Linux 2023 ARM64 (tab 8 § Dựng lại từ đầu, bước 2). Chạy bằng root qua SSM; chạy lại được.
#   TMS_ENV=staging bash bootstrap.sh            # tuỳ chọn: AWS_REGION, DB_IMAGE_TAG
# Cần cloudwatch-agent.json và compose.yaml nằm cạnh script.
# Ảnh tms-app do lần triển khai đầu kéo, vì cần biết tag (Đ-33).
# Máy khôi phục thử (ops/restore-check) không đọc được SSM và không gửi số đo: ECR_REGISTRY, SKIP_CLOUDWATCH_AGENT=1.
set -euo pipefail

: "${TMS_ENV:?đặt TMS_ENV=staging hoặc prod}"
case $TMS_ENV in
  staging | prod) ;;
  *)
    echo "TMS_ENV phải là staging hoặc prod" >&2
    exit 64
    ;;
esac

region=${AWS_REGION:-ap-southeast-1}
root=${ROOT:-} # chỉ kiểm thử mới đặt
here=$(cd "$(dirname "$0")" && pwd)
export AWS_REGION=$region

compose_version=v5.8.0
compose_sha256=1a9c918b2fb49b9c87f0018c64b5abd0d30715155e98dc939779fbaee6c414d3 # linux-aarch64
# ảnh đọc từ compose.yaml để Dependabot nâng một nơi là đủ
caddy_image=$(sed -n 's/^    image: \(caddy:[^ ]*\).*/\1/p' "$here/compose.yaml")
redis_image=$(sed -n 's/^    image: \(redis:[^ ]*\).*/\1/p' "$here/compose.yaml")
: "${caddy_image:?không thấy ảnh caddy trong compose.yaml}" "${redis_image:?không thấy ảnh redis trong compose.yaml}"

step() { echo "== $*"; }

step "Gói hệ thống"
dnf install -y docker amazon-cloudwatch-agent amazon-ecr-credential-helper

step "Docker Compose $compose_version"
plugin=$root/usr/local/lib/docker/cli-plugins/docker-compose
if ! { [ -x "$plugin" ] && echo "$compose_sha256  $plugin" | sha256sum -c --status; }; then
  mkdir -p "$(dirname "$plugin")"
  curl -fsSL -o "$plugin.tmp" \
    "https://github.com/docker/compose/releases/download/$compose_version/docker-compose-linux-aarch64"
  echo "$compose_sha256  $plugin.tmp" | sha256sum -c -
  chmod 0755 "$plugin.tmp"
  mv "$plugin.tmp" "$plugin"
fi

step "Thư mục /opt/tms"
mkdir -p "$root/opt/tms/bin" "$root/opt/tms/web"
chmod 0750 "$root/opt/tms" "$root/opt/tms/bin"

if [ "$TMS_ENV" = staging ]; then
  step "Swap 2 GB (t4g.small, Đ-33)"
  swapfile=$root/swapfile
  if [ ! -f "$swapfile" ]; then
    dd if=/dev/zero of="$swapfile.tmp" bs=1M count=2048 status=none
    chmod 600 "$swapfile.tmp"
    mkswap "$swapfile.tmp"
    mv "$swapfile.tmp" "$swapfile"
  fi
  if ! grep -q '^/swapfile ' "$root/etc/fstab"; then
    echo '/swapfile none swap sw 0 0' >>"$root/etc/fstab"
  fi
  if ! swapon --show=NAME --noheadings | grep -qx /swapfile; then
    swapon "$swapfile"
  fi
fi

step "Docker"
systemctl enable --now docker

step "ECR bằng vai trò máy"
registry=${ECR_REGISTRY:-}
if [ -z "$registry" ]; then
  registry=$(aws ssm get-parameter --region "$region" --name "/tms/$TMS_ENV/config/ecr-registry" \
    --query Parameter.Value --output text)
fi
mkdir -p "$root/root/.docker"
printf '{"credHelpers":{"%s":"ecr-login"}}\n' "$registry" >"$root/root/.docker/config.json"

if [ "${SKIP_CLOUDWATCH_AGENT:-}" != 1 ]; then
  step "CloudWatch agent (chỉ số đo máy; log đi bằng log driver awslogs)"
  agent=$root/opt/aws/amazon-cloudwatch-agent
  mkdir -p "$agent/etc"
  cp "$here/cloudwatch-agent.json" "$agent/etc/tms.json"
  "$agent/bin/amazon-cloudwatch-agent-ctl" -a fetch-config -m ec2 -s -c "file:$agent/etc/tms.json"
fi

step "Kéo sẵn ảnh không đổi theo bản"
export DOCKER_CONFIG="$root/root/.docker" # SSM Run Command có thể không đặt HOME
docker pull "$caddy_image"
docker pull "$redis_image"
if [ -n "${DB_IMAGE_TAG:-}" ]; then
  docker pull "$registry/tms-postgres:$DB_IMAGE_TAG"
fi

step "Xong"
