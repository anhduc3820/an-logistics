-- "Chỉ thêm khi chưa có" (tab 3, Đ-13, Đ-23). Tên bắt đầu bằng zz_ để chạy SAU R__shared_seed_company (Đ-32).
-- Dòng p chỉ ghi cho vai trò vừa tạo: quyền quản trị đã bỏ không bị thêm lại. Thêm quyền mới về sau phải làm cả
-- hai: thêm vào khối grants dưới đây (cơ sở dữ liệu mới) và viết migration V gán cho vai trò đã có (on conflict do
-- nothing, tăng authz_policy_version), vì migration V chạy trước R__ nên trên cơ sở dữ liệu trống chưa có vai trò.
with defaults (code, name) as (values
  ('ADMIN', 'Quản trị'), ('DISPATCHER', 'Điều phối'), ('ACCOUNTANT', 'Kế toán'),
  ('DIRECTOR', 'Ban giám đốc'), ('DRIVER', 'Tài xế')
),
new_roles as (
  insert into identity.roles (company_id, code, name, is_system)
  select c.id, d.code, d.name, true from shared.companies c cross join defaults d
  on conflict (company_id, code) do nothing
  returning company_id, code
),
grants (role_code, permission_code) as (values
-- grants:begin
  ('ADMIN','user.manage'), ('ADMIN','settings.manage'), ('ADMIN','masterdata.read'),
  ('ADMIN','masterdata.write'), ('ADMIN','contract.write'), ('ADMIN','carrier.write'),
  ('ADMIN','fleet.read'), ('ADMIN','fleet.write'), ('ADMIN','fleet.status'), ('ADMIN','order.read'),
  ('ADMIN','order.write'), ('ADMIN','trip.read'), ('ADMIN','trip.dispatch'), ('ADMIN','map.view'),
  ('ADMIN','paperwork.read'), ('ADMIN','statement.read'), ('ADMIN','report.read'), ('ADMIN','audit.read'),
  ('DISPATCHER','masterdata.read'), ('DISPATCHER','masterdata.write'), ('DISPATCHER','carrier.write'),
  ('DISPATCHER','fleet.read'), ('DISPATCHER','fleet.status'), ('DISPATCHER','order.read'),
  ('DISPATCHER','order.write'), ('DISPATCHER','trip.read'), ('DISPATCHER','trip.dispatch'),
  ('DISPATCHER','trip.backfill'), ('DISPATCHER','trip.edit_completed'), ('DISPATCHER','workitem.handle'),
  ('DISPATCHER','map.view'), ('DISPATCHER','paperwork.read'), ('DISPATCHER','statement.read'),
  ('DISPATCHER','report.read'),
  ('ACCOUNTANT','masterdata.read'), ('ACCOUNTANT','contract.write'), ('ACCOUNTANT','fleet.read'),
  ('ACCOUNTANT','order.read'), ('ACCOUNTANT','trip.read'), ('ACCOUNTANT','edit.approve'),
  ('ACCOUNTANT','map.view'), ('ACCOUNTANT','paperwork.read'), ('ACCOUNTANT','paperwork.office'),
  ('ACCOUNTANT','statement.read'), ('ACCOUNTANT','statement.export'), ('ACCOUNTANT','statement.manage'),
  ('ACCOUNTANT','period.close'), ('ACCOUNTANT','period.reopen.request'), ('ACCOUNTANT','report.read'),
  ('ACCOUNTANT','audit.read.settlement'),
  ('DIRECTOR','masterdata.read'), ('DIRECTOR','fleet.read'), ('DIRECTOR','order.read'),
  ('DIRECTOR','trip.read'), ('DIRECTOR','map.view'), ('DIRECTOR','paperwork.read'),
  ('DIRECTOR','statement.read'), ('DIRECTOR','statement.export'), ('DIRECTOR','period.reopen.approve'),
  ('DIRECTOR','report.read'), ('DIRECTOR','report.export'), ('DIRECTOR','audit.read'),
  ('DIRECTOR','sos.escalation'),
  ('DRIVER','driver.self')
-- grants:end
),
new_rules as (
  insert into identity.casbin_rule (ptype, v0, v1, v2)
  select 'p', n.code, n.company_id::text, g.permission_code
  from new_roles n join grants g on g.role_code = n.code
  on conflict do nothing
  returning id
)
update identity.authz_policy_version set version = version + 1, updated_at = now()
where id = 1 and exists (select 1 from new_rules);
