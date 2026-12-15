#!/usr/bin/env bash
# Triển khai một gói phát hành lên máy này (tab 8 § Quy trình CI/CD). Chạy bằng root qua SSM Run Command.
#   bash deploy.sh <staging|prod> <mã commit>
# Gói ở s3://<bucket static>/releases/<mã>/. Quay lại bản cũ: chạy lại với mã trong /opt/tms/.previous_tag.
set -euo pipefail

env=${1:-}
sha=${2:-}
case $env in
  staging | prod) ;;
  *)
    echo "cách dùng: deploy.sh <staging|prod> <mã commit 40 ký tự>" >&2
    exit 64
    ;;
esac
if ! [[ $sha =~ ^[0-9a-f]{40}$ ]]; then
  echo "mã commit không hợp lệ: $sha" >&2
  exit 64
fi

export AWS_REGION=${AWS_REGION:-ap-southeast-1}
root=${ROOT:-} # chỉ kiểm thử mới đặt
tms=$root/opt/tms
# bootstrap.sh đặt amazon-ecr-credential-helper ở đây; SSM Run Command có thể không đặt HOME
export DOCKER_CONFIG=$root/root/.docker

step() { echo "== $*"; }
# --progress quiet: đầu ra SSM chỉ giữ vài nghìn ký tự đầu, không để tiến độ kéo ảnh chiếm hết
compose() {
  docker compose --progress quiet --project-directory "$tms" -f "$tms/compose.yaml" --env-file "$tms/.env" "$@"
}

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

step "Tải gói phát hành $sha"
bucket=$(aws ssm get-parameter --name "/tms/$env/config/bucket-static" --query Parameter.Value --output text)
for file in release.tgz release.sha256; do
  aws s3 cp --region "$AWS_REGION" "s3://$bucket/releases/$sha/$file" "$work/$file"
done
(cd "$work" && sha256sum -c release.sha256)
release=$work/release
mkdir "$release"
tar -C "$release" -xzf "$work/release.tgz"

app_tag=$(sed -n 's/^APP_TAG=//p' "$release/VERSION")
db_tag=$(sed -n 's/^DB_IMAGE_TAG=//p' "$release/VERSION")
if [ "$app_tag" != "$sha" ]; then
  echo "gói ghi mã '$app_tag', không phải $sha" >&2
  exit 65
fi

# máy vừa được bật thì Docker có thể chưa sẵn sàng
for _ in $(seq 1 30); do
  if docker info >/dev/null 2>&1; then break; fi
  sleep 2
done
docker info >/dev/null

mkdir -p "$tms/bin" "$tms/web"
# không đụng container khi đang sao lưu (backup.sh giữ cùng khoá): khung triển khai prod 03:00–06:00 trùm lên giờ sao lưu 03:30
if command -v flock >/dev/null; then
  exec 9>"$tms/.backup.lock"
  if ! flock -w 600 9; then
    echo "sao lưu chạy quá 10 phút; triển khai lại sau khi nó xong" >&2
    exit 1
  fi
fi

step "Cấu hình"
TMS_ENV=$env APP_TAG=$app_tag DB_IMAGE_TAG=$db_tag bash "$release/bin/render-env.sh" "$work/env"
# .current_tag là bản gần nhất đã qua kiểm tra nhanh; .previous_tag dùng để quay lại
if [ -f "$tms/.current_tag" ] && [ "$(cat "$tms/.current_tag")" != "$sha" ]; then
  cp "$tms/.current_tag" "$tms/.previous_tag"
fi
# dấu bền: lần triển khai hỏng giữa chừng thì lần sau vẫn tạo lại caddy
if [ -f "$tms/Caddyfile" ] && ! cmp -s "$release/Caddyfile" "$tms/Caddyfile"; then touch "$tms/.caddy_pending"; fi
install -m 0600 "$work/env" "$tms/.env"
install -m 0644 "$release/compose.yaml" "$tms/compose.yaml"
cp "$release/Caddyfile" "$tms/Caddyfile" # ghi đè tại chỗ: file này được gắn đơn lẻ vào container
chmod 0644 "$tms/Caddyfile"
install -m 0755 "$release"/bin/*.sh "$tms/bin/"

step "Kéo ảnh và khởi động"
compose pull --quiet
if ! compose up -d --remove-orphans --wait --wait-timeout "${DEPLOY_TIMEOUT:-300}"; then
  # không in log ra ngoài: đầu ra này đi vào log GitHub Actions của một kho công khai (tab 7)
  (umask 077 && compose logs --tail 200 app >"$tms/last-failed-deploy.log" 2>&1) || true
  echo "ứng dụng không khoẻ sau khi triển khai. Xem log group /tms/$env/app hoặc $tms/last-failed-deploy.log" >&2
  exit 1
fi

step "Sao lưu: stanza và kiểm đường đẩy WAL"
compose exec -T -u postgres db pgbackrest --stanza=tms stanza-create
compose exec -T -u postgres db pgbackrest --stanza=tms check

# đặt sau khi có stanza; unit đi trong gói nên đổi lịch cũng chỉ cần triển khai
step "Hẹn giờ sao lưu"
units=$root/etc/systemd/system
mkdir -p "$units"
install -m 0644 "$release"/systemd/*.service "$release"/systemd/*.timer "$units/"
systemctl daemon-reload
systemctl enable --now tms-backup-full.timer tms-backup-diff.timer tms-wal-age.timer

step "Giao diện"
for app in admin driver; do
  rm -rf "$tms/web/$app.new" "$tms/web/$app.old"
  cp -R "$release/web/$app" "$tms/web/$app.new"
  chmod -R a+rX "$tms/web/$app.new"
  # đổi tên từng thư mục con; không đổi tên web/ vì Caddy gắn thư mục đó
  if [ -d "$tms/web/$app" ]; then mv "$tms/web/$app" "$tms/web/$app.old"; fi
  mv "$tms/web/$app.new" "$tms/web/$app"
  rm -rf "$tms/web/$app.old"
done
if [ -f "$tms/.caddy_pending" ]; then
  compose up -d --no-deps --force-recreate caddy
  rm "$tms/.caddy_pending"
fi

step "Kiểm tra nhanh"
domain=$(sed -n "s/^TMS_DOMAIN='\(.*\)'$/\1/p" "$tms/.env")
SMOKE_RESOLVE="$domain:443:127.0.0.1" bash "$tms/bin/smoke.sh" "https://$domain"
echo "$sha" >"$tms/.current_tag"

# giữ đĩa không đầy; quay lại bản cũ thì kéo lại từ ECR
docker image prune -af --filter until=168h >/dev/null || true
step "Xong: $env chạy $sha"
