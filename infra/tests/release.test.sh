#!/usr/bin/env bash
# infra/ci: gói phát hành đủ thứ deploy.sh cần; ssm-deploy.sh báo đúng kết quả (aws giả; cần jq).
# shellcheck disable=SC2329,SC2016 # hàm gọi qua check; nội dung lệnh giả chỉ mở rộng khi nó chạy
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
fails() { ! "$@" >/dev/null 2>&1; }

# --- gói phát hành, dựng từ một bản sao repo tối thiểu
repo=$work/repo
mkdir -p "$repo/frontend/apps/admin/dist/assets" "$repo/frontend/apps/driver/dist"
echo admin >"$repo/frontend/apps/admin/dist/index.html"
echo js >"$repo/frontend/apps/admin/dist/assets/a.js"
echo driver >"$repo/frontend/apps/driver/dist/index.html"
cp -R "$infra" "$repo/infra"
sha=1111111111111111111111111111111111111111
(cd "$repo" && bash infra/ci/package-release.sh $sha 18-3.6-abc "$work/out")
check "sha256 khớp" bash -c 'cd "$1" && sha256sum -c --status release.sha256' _ "$work/out"
check "có deploy.sh ngoài gói" cmp -s "$work/out/deploy.sh" "$infra/bin/deploy.sh"
files=$(tar -tzf "$work/out/release.tgz")
for file in web/admin/index.html web/admin/assets/a.js web/driver/index.html compose.yaml Caddyfile \
  bin/deploy.sh bin/render-env.sh bin/smoke.sh bin/backup.sh bin/backup-failed.sh bin/wal-age.sh \
  systemd/tms-backup-full.timer systemd/tms-backup-diff.service systemd/tms-backup-failed.service systemd/tms-wal-age.timer bootstrap.sh cloudwatch-agent.json VERSION; do
  check "gói có $file" grep -qx "./$file" <<<"$files"
done
check "gói không mang file môi trường" fails grep -E '(^|/)\.env' <<<"$files"
check "VERSION ghi hai tag" test "$(tar -xzOf "$work/out/release.tgz" ./VERSION)" = "APP_TAG=$sha
DB_IMAGE_TAG=18-3.6-abc"

# --- ssm-deploy.sh
if ! command -v jq >/dev/null; then
  echo "bỏ qua ssm-deploy.sh: máy này không có jq"
  exit "$failed"
fi
mkdir -p "$work/bin"
cat >"$work/bin/aws" <<'EOF'
#!/usr/bin/env bash
echo "aws $*" >>"$LOG"
case "$*" in
  "ssm send-command"*) echo cmd-1 ;;
  *"--query Status"*) echo "$FAKE_STATUS" ;;
  *) echo output ;;
esac
EOF
chmod +x "$work/bin/aws"
export LOG=$work/log AWS_REGION=ap-southeast-1 POLL_SECONDS=0
: >"$LOG"
ssm() { FAKE_STATUS=$1 PATH="$work/bin:$PATH" bash "$infra/ci/ssm-deploy.sh" staging "$sha" i-0abc ex-static; }
check "thành công thì mã 0" ssm Success
check "gửi đúng máy" grep -qF "send-command --instance-ids i-0abc" "$LOG"
check "lệnh tải deploy.sh của đúng bản" grep -qF "s3://ex-static/releases/$sha/deploy.sh" "$LOG"
check "lệnh chạy đúng môi trường" grep -qF "deploy.sh\\\" staging $sha" "$LOG"
check "thất bại thì mã khác 0" fails ssm Failed

exit "$failed"
