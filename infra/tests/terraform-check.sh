#!/usr/bin/env bash
# Kiểm Terraform không cần tài khoản AWS: fmt, init không backend, validate, test với nhà cung cấp giả.
# CI chạy script này (pr.yml, job terraform); trên máy: TERRAFORM=/đường/dẫn/terraform bash infra/tests/terraform-check.sh
set -euo pipefail

cd "$(dirname "$0")/../terraform"
tf="${TERRAFORM:-terraform}"

"$tf" fmt -check -recursive -diff

# Gốc: phiên bản provider khoá trong .terraform.lock.hcl đã commit.
for dir in global envs/staging envs/prod; do
  [ -d "$dir" ] || continue
  echo "== $dir"
  "$tf" -chdir="$dir" init -backend=false -input=false -lockfile=readonly
  "$tf" -chdir="$dir" validate
  if [ -d "$dir/tests" ]; then
    "$tf" -chdir="$dir" test
  fi
done

# Module: không có lock riêng; "test" tự kiểm cấu hình, kể cả provider alias.
for dir in modules/*/; do
  [ -d "$dir" ] || continue
  echo "== $dir"
  "$tf" -chdir="$dir" init -backend=false -input=false
  "$tf" -chdir="$dir" test
done
