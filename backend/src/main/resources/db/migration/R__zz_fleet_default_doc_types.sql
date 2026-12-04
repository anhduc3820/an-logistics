-- 7 loại giấy tờ mặc định theo Đ-14 (chỉ thêm khi chưa có, quản trị sửa được).
-- Tiền tố R__zz_ để chạy sau R__shared_seed_company.sql.

with company as (
  select id from shared.companies where code = 'ANL'
),
default_doc_types(code, owner_type, name, has_expiry, blocks_assignment, applies_to_kinds) as (
  values
    ('REGISTRATION', 'VEHICLE', 'Giấy đăng ký xe', false, false, '{}'::text[]),
    ('INSPECTION', 'VEHICLE', 'Đăng kiểm', true, true, '{}'::text[]),
    ('BADGE', 'VEHICLE', 'Phù hiệu xe tải', true, true, array['TRUCK', 'TRACTOR']),
    ('MANDATORY_INSURANCE', 'VEHICLE', 'Bảo hiểm TNDS bắt buộc', true, true, '{}'::text[]),
    ('HULL_INSURANCE', 'VEHICLE', 'Bảo hiểm vật chất xe', true, false, '{}'::text[]),
    ('ACCESS_PERMIT', 'VEHICLE', 'Giấy phép, thẻ ra vào', true, false, '{}'::text[]),
    ('DRIVER_LICENSE', 'DRIVER', 'Giấy phép lái xe (GPLX)', true, true, '{}'::text[])
)
insert into fleet.compliance_document_types (
  company_id, code, owner_type, name, has_expiry, blocks_assignment, applies_to_kinds
)
select
  company.id, d.code, d.owner_type, d.name, d.has_expiry, d.blocks_assignment, d.applies_to_kinds
from company
cross join default_doc_types d
on conflict (company_id, code) do nothing;
