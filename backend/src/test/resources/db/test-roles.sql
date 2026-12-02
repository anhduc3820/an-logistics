-- Vai trò DB cho kiểm thử tích hợp, giống infra/postgres/initdb/01-roles.sh (tab 3 § Quyền cơ sở dữ liệu).
-- Chạy bằng siêu người dùng của container trên DB "test" trước khi Flyway chạy.
create role tms_owner login password 'owner';
create role tms_app login password 'app';
create role tms_readonly login password 'readonly';
grant create, connect on database test to tms_owner;
grant connect on database test to tms_app, tms_readonly;
-- extension tạo bằng siêu người dùng, ở public, như script cục bộ (postgis không "trusted" nên tms_owner không tạo được)
create extension if not exists postgis;
create extension if not exists pg_trgm;
revoke create on schema public from public;
