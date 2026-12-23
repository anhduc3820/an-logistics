#!/usr/bin/env bash
# Sinh /opt/tms/.env từ SSM Parameter Store (tab 8). Khoá và mẫu: infra/.env.server.example.
#   TMS_ENV=staging APP_TAG=<mã commit> DB_IMAGE_TAG=<tag> bash render-env.sh <file ra>
# Không in giá trị nào. Thiếu tham số thì dừng và không để lại file dở.
set -euo pipefail
export LC_ALL=C
umask 077

out=${1:?cần đường dẫn file ra}
: "${TMS_ENV:?}" "${APP_TAG:?}" "${DB_IMAGE_TAG:?}"
prefix=/tms/$TMS_ENV/

die() {
  echo "render-env: $*" >&2
  exit 1
}

# mỗi tham số một dòng "tên<TAB>giá trị"; dòng không bắt đầu bằng tiền tố là phần thừa của giá trị nhiều dòng
declare -A param
last=
while IFS= read -r row; do
  case $row in
    "$prefix"*$'\t'*) ;;
    *) die "giá trị của tham số $last có xuống dòng; đặt lại tham số đó" ;;
  esac
  name=${row%%$'\t'*}
  param[${name#"$prefix"}]=${row#*$'\t'}
  last=$name
done < <(aws ssm get-parameters-by-path --path "$prefix" --recursive --with-decryption \
  --query 'Parameters[].[Name,Value]' --output text)
need() {
  [ -n "${param[$1]:-}" ] || die "thiếu tham số $prefix$1"
}
for key in config/domain config/region config/ecr-registry config/bucket-proofs config/bucket-static \
  config/bucket-backups config/java-xmx config/pg-shared-buffers config/redis-maxmemory config/db-url \
  config/push-sender config/mail-sender config/tracking-provider config/geocoding-provider \
  db/postgres-password db/owner-password db/app-password db/readonly-password redis/password; do
  need "$key"
done

urlencode() {
  local hex char encoded=
  for hex in $(printf %s "$1" | od -An -v -tx1); do
    # shellcheck disable=SC2059 # chuỗi định dạng chỉ gồm \x và hai chữ số hex
    char=$(printf "\\x$hex")
    case $char in
      [a-zA-Z0-9._~-]) encoded+=$char ;;
      *) encoded+=%${hex^^} ;;
    esac
  done
  printf %s "$encoded"
}
redis_url=${param[redis/url]:-redis://:$(urlencode "${param[redis/password]}")@redis:6379}

tmp=$(mktemp "$out.XXXXXX")
trap 'rm -f "$tmp"' EXIT
# Trong .env của compose, giá trị trong nháy đơn được giữ nguyên văn.
put() {
  case $2 in
    *\'* | *\\) die "giá trị của $1 chứa dấu nháy đơn hoặc kết thúc bằng \\; đổi giá trị tham số" ;;
  esac
  printf "%s='%s'\n" "$1" "$2" >>"$tmp"
}

put TMS_ENV "$TMS_ENV"
put TMS_DOMAIN "${param[config/domain]}"
put AWS_REGION "${param[config/region]}"
put ECR "${param[config/ecr-registry]}"
put APP_TAG "$APP_TAG"
put DB_IMAGE_TAG "$DB_IMAGE_TAG"
put JAVA_XMX "${param[config/java-xmx]}"
put PG_SHARED_BUFFERS "${param[config/pg-shared-buffers]}"
put REDIS_MAXMEMORY "${param[config/redis-maxmemory]}"
put S3_REGION "${param[config/region]}"
put S3_BUCKET_PROOFS "${param[config/bucket-proofs]}"
put S3_BUCKET_STATIC "${param[config/bucket-static]}"
put S3_BUCKET_BACKUPS "${param[config/bucket-backups]}"
put SPRING_PROFILES_ACTIVE aws
put DB_URL "${param[config/db-url]}"
put DB_APP_USER tms_app
put DB_APP_PASSWORD "${param[db/app-password]}"
put DB_OWNER_USER tms_owner
put DB_OWNER_PASSWORD "${param[db/owner-password]}"
put REDIS_URL "$redis_url"
put POSTGRES_PASSWORD "${param[db/postgres-password]}"
put TMS_READONLY_PASSWORD "${param[db/readonly-password]}"
put REDIS_PASSWORD "${param[redis/password]}"

# Tích hợp ngoài: trạng thái phải viết rõ, "none" là tắt (ENG-504). Terraform đặt bốn tham số này.
put TMS_PUSH_SENDER "${param[config/push-sender]}"
put TMS_MAIL_SENDER "${param[config/mail-sender]}"
put TMS_TRACKING_PROVIDER "${param[config/tracking-provider]}"
put TMS_GEOCODING_PROVIDER "${param[config/geocoding-provider]}"

# Khoá và địa chỉ đi kèm: tuỳ chọn, chủ dự án đặt bằng tay khi bật tích hợp (P20).
optional() { # tên biến, tên tham số
  if [ -n "${param[$2]:-}" ]; then put "$1" "${param[$2]}"; fi
}
optional TMS_MAIL_FROM config/mail-from
optional TMS_VAPID_PUBLIC_KEY push/vapid-public-key
optional TMS_VAPID_PRIVATE_KEY push/vapid-private-key
optional TMS_VAPID_SUBJECT push/vapid-subject
optional TMS_APNS_ENABLED config/apns-enabled
optional TMS_APNS_BASE_URL push/apns-base-url
optional TMS_APNS_KEY_ID push/apns-key-id
optional TMS_APNS_TEAM_ID push/apns-team-id
optional TMS_APNS_TOPIC push/apns-topic
optional TMS_APNS_PRIVATE_KEY push/apns-private-key
optional TMS_ANDROID_PACKAGE config/android-package
optional TMS_ANDROID_SHA256 config/android-sha256
optional TMS_VIETMAP_API_KEY geocoding/vietmap-api-key

mv "$tmp" "$out"
