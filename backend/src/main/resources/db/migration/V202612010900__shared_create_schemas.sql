-- Mỗi phân hệ một schema; phân hệ order dùng schema ordering (tab 3 § Quy ước, ADR-03).
-- postgis không phải extension "trusted": tạo trước bằng siêu người dùng (infra/local/db-init, P03 trên AWS);
-- câu dưới chỉ để môi trường thiếu thì báo lỗi rõ ràng.
create extension if not exists postgis;
create extension if not exists pg_trgm;

create schema if not exists shared;
create schema if not exists settings;
create schema if not exists identity;
create schema if not exists audit;
create schema if not exists notification;
create schema if not exists masterdata;
create schema if not exists fleet;
create schema if not exists ordering;
create schema if not exists dispatch;
create schema if not exists execution;
create schema if not exists tracking;
create schema if not exists documents;
create schema if not exists settlement;
create schema if not exists reporting;

-- tab 3 § Quyền cơ sở dữ liệu: tms_app có SELECT, INSERT, UPDATE trên bảng nghiệp vụ.
-- DELETE chỉ cấp riêng cho bảng kỹ thuật, trong migration tạo ra bảng đó (Đ-09).
-- Bảng chỉ ghi thêm (audit_log, driver_events, proofs, statement_versions) thu hồi UPDATE ở migration của bảng.
do $$
declare
  s text;
begin
  foreach s in array array['shared', 'settings', 'identity', 'audit', 'notification', 'masterdata', 'fleet',
                           'ordering', 'dispatch', 'execution', 'tracking', 'documents', 'settlement'] loop
    execute format('grant usage on schema %I to tms_app', s);
    execute format('alter default privileges for role tms_owner in schema %I '
                   'grant select, insert, update on tables to tms_app', s);
    execute format('alter default privileges for role tms_owner in schema %I '
                   'grant usage, select on sequences to tms_app', s);
  end loop;
end $$;

-- tms_readonly chỉ đọc schema reporting (view), không đọc bảng vận hành
grant usage on schema reporting to tms_app, tms_readonly;
alter default privileges for role tms_owner in schema reporting grant select on tables to tms_app, tms_readonly;
