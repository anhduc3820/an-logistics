#!/bin/sh
# Tạo ba vai trò theo tab 3 § Quyền cơ sở dữ liệu. Chỉ chạy lần đầu, khi volume còn trống.
# Quyền trên từng schema/bảng do migration của P01 cấp (GRANT + ALTER DEFAULT PRIVILEGES).
set -eu

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres \
  -v owner_pw="$TMS_OWNER_PASSWORD" -v app_pw="$TMS_APP_PASSWORD" -v ro_pw="$TMS_READONLY_PASSWORD" <<'SQL'
CREATE ROLE tms_owner LOGIN PASSWORD :'owner_pw';
CREATE ROLE tms_app LOGIN PASSWORD :'app_pw';
CREATE ROLE tms_readonly LOGIN PASSWORD :'ro_pw';
CREATE DATABASE tms OWNER tms_owner;
REVOKE ALL ON DATABASE tms FROM PUBLIC;
GRANT CONNECT ON DATABASE tms TO tms_app, tms_readonly;
SQL

# Extension cần quyền siêu người dùng; migration P01 vẫn viết CREATE EXTENSION IF NOT EXISTS cho môi trường AWS.
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname tms <<'SQL'
CREATE EXTENSION IF NOT EXISTS postgis;
CREATE EXTENSION IF NOT EXISTS pg_trgm;
REVOKE CREATE ON SCHEMA public FROM PUBLIC;
SQL
