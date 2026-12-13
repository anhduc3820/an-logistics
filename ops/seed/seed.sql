-- Dữ liệu giả lập ban đầu (P05-T08, tab 9 § Dữ liệu giả lập).
-- Chạy lại nhiều lần không trùng (idempotent). Không dùng tên hay số điện thoại người thật.
-- Mật khẩu tài khoản demo mặc định: truyền qua biến psql :demo_password_hash (Argon2id).

begin;

-- 1. Công ty và chi nhánh
insert into shared.companies (code, name, tax_code)
values ('ANL', 'An Logistics Vina (Demo)', '0310000001')
on conflict (code) do nothing;

with c as (select id from shared.companies where code = 'ANL')
insert into shared.branches (company_id, code, name, address_text)
select c.id, b.code, b.name, b.address
from c
cross join (values
  ('HCM', 'Trụ sở TP.HCM', 'Khu Công Nghệ Cao, TP. Thủ Đức, TP.HCM'),
  ('BDG', 'Chi nhánh Bình Dương', 'KCN VSIP I, TP. Thuận An, Bình Dương')
) as b(code, name, address)
on conflict (company_id, code) do nothing;

-- 2. Năm tài khoản demo theo 5 vai trò (số điện thoại giả lập +84900000001..005)
with c as (select id from shared.companies where code = 'ANL'),
demo_users (phone, full_name) as (values
  ('+84900000001', 'Demo Quản Trị'),
  ('+84900000002', 'Demo Điều Phối'),
  ('+84900000003', 'Demo Kế Toán'),
  ('+84900000004', 'Demo Giám Đốc'),
  ('+84900000005', 'Demo Tài Xế 00')
)
insert into identity.users (company_id, phone, full_name, password_hash, must_change_password, status)
select c.id, u.phone, u.full_name, :'demo_password_hash', false, 'ACTIVE'
from c cross join demo_users u
on conflict (phone) do nothing;

-- Gán vai trò ở câu riêng: cùng một câu thì chưa thấy dòng users vừa chèn
with demo_roles (phone, role_code) as (values
  ('+84900000001', 'ADMIN'),
  ('+84900000002', 'DISPATCHER'),
  ('+84900000003', 'ACCOUNTANT'),
  ('+84900000004', 'DIRECTOR'),
  ('+84900000005', 'DRIVER')
)
insert into identity.casbin_rule (ptype, v0, v1, v2)
select 'g', u.id::text, d.role_code, u.company_id::text
from identity.users u
join demo_roles d on d.phone = u.phone
where not exists (
  select 1 from identity.casbin_rule r
  where r.ptype = 'g' and r.v0 = u.id::text and r.v1 = d.role_code and r.v2 = u.company_id::text
);

-- 3. Năm loại xe tiêu chuẩn (MDM-01)
with c as (select id from shared.companies where code = 'ANL')
insert into masterdata.vehicle_types (
  company_id, code, name, kind, payload_kg, gross_weight_kg, volume_m3, pallet_capacity, body_type, equipment
)
select c.id, vt.code, vt.name, vt.kind, vt.payload_kg, vt.gross_weight_kg, vt.volume_m3, vt.pallet_capacity, vt.body_type, vt.equipment
from c
cross join (values
  ('XE-1T5',   'Xe tải 1.5T thùng kín',      'TRUCK',   1500::numeric,  3490::numeric,  8.5::numeric,  4::smallint,  'CLOSED',            '{}'::text[]),
  ('XE-3T5',   'Xe tải 3.5T mui bạt',        'TRUCK',   3490::numeric,  7200::numeric, 16.0::numeric,  8::smallint,  'CANVAS',            '{}'::text[]),
  ('XE-8T',    'Xe tải 8T thùng kín',        'TRUCK',   8000::numeric, 15500::numeric, 38.0::numeric, 14::smallint,  'CLOSED',            array['TAIL_LIFT']),
  ('DAU-KEO',  'Xe đầu kéo 2 cầu',           'TRACTOR', null::numeric, 24000::numeric, null::numeric, null::smallint, null::text,         '{}'::text[]),
  ('MOOC-40',  'Sơ mi rơ-moóc xương 40ft',   'TRAILER', 30000::numeric, 38000::numeric, 68.0::numeric, 22::smallint, 'CONTAINER_CHASSIS', '{}'::text[])
) as vt(code, name, kind, payload_kg, gross_weight_kg, volume_m3, pallet_capacity, body_type, equipment)
on conflict (company_id, code) do nothing;

-- 4. 30 xe đội nhà (MDM-02) kèm giấy tờ đăng kiểm & bảo hiểm còn hạn
with c as (select id from shared.companies where code = 'ANL'),
     b as (select id from shared.branches where code = 'HCM' limit 1),
     vtypes as (
       select code, id, kind, row_number() over (order by code) as rn
       from masterdata.vehicle_types
       where company_id = (select id from c)
         and code in ('XE-1T5', 'XE-3T5', 'XE-8T', 'DAU-KEO', 'MOOC-40')
     ),
     seq as (select generate_series(1, 30) as n)
insert into fleet.vehicles (company_id, branch_id, plate, plate_normalized, kind, vehicle_type_id, ownership, availability)
select
  c.id,
  b.id,
  case when vt.kind = 'TRAILER'
       then '51R-900.' || lpad(seq.n::text, 2, '0')
       else '51C-900.' || lpad(seq.n::text, 2, '0')
  end,
  case when vt.kind = 'TRAILER'
       then '51R900' || lpad(seq.n::text, 2, '0')
       else '51C900' || lpad(seq.n::text, 2, '0')
  end,
  vt.kind,
  vt.id,
  'OWNED',
  'AVAILABLE'
from c, b, seq
join vtypes vt on vt.rn = ((seq.n - 1) % 5) + 1
on conflict (company_id, plate_normalized) do nothing;

with c as (select id from shared.companies where code = 'ANL')
insert into fleet.compliance_documents (company_id, owner_type, owner_id, doc_type, doc_no, issued_on, expires_on)
select v.company_id, 'VEHICLE', v.id, d.doc_type, d.doc_type || '-' || v.plate_normalized, date '2026-01-15', date '2027-06-30'
from fleet.vehicles v
cross join (values ('INSPECTION'), ('MANDATORY_INSURANCE'), ('BADGE')) as d(doc_type)
where v.company_id = (select id from c)
  and not exists (
    select 1 from fleet.compliance_documents cd
    where cd.company_id = v.company_id and cd.owner_type = 'VEHICLE' and cd.owner_id = v.id and cd.doc_type = d.doc_type
  );

-- Giấy tờ để thử nhắc hạn và chặn gán (P10; BR-07, BR-21): một xe hết hạn đăng kiểm, một xe sắp hết hạn.
update fleet.compliance_documents cd
set expires_on = current_date + e.days
from fleet.vehicles v
join (values ('51C90005', -3), ('51C90010', 10)) as e(plate, days) on e.plate = v.plate_normalized
where cd.company_id = v.company_id and cd.owner_type = 'VEHICLE' and cd.owner_id = v.id
  and cd.doc_type = 'INSPECTION';

-- 5. 60 tài xế giả lập (MDM-03) kèm GPLX
with c as (select id from shared.companies where code = 'ANL'),
     seq as (select generate_series(1, 60) as n)
insert into identity.users (company_id, phone, full_name, password_hash, must_change_password, status)
select
  c.id,
  '+84900001' || lpad(seq.n::text, 3, '0'),
  'Tài xế giả lập ' || lpad(seq.n::text, 2, '0'),
  :'demo_password_hash',
  false,
  'ACTIVE'
from c, seq
on conflict (phone) do nothing;

with c as (select id from shared.companies where code = 'ANL')
insert into identity.casbin_rule (ptype, v0, v1, v2)
select 'g', u.id::text, 'DRIVER', u.company_id::text
from identity.users u
where u.company_id = (select id from c)
  and u.phone like '+84900001%'
  and not exists (
    select 1 from identity.casbin_rule r
    where r.ptype = 'g' and r.v0 = u.id::text and r.v1 = 'DRIVER' and r.v2 = u.company_id::text
  );

with c as (select id from shared.companies where code = 'ANL'),
     b as (select id from shared.branches where code = 'HCM' limit 1)
insert into fleet.drivers (company_id, branch_id, user_id, employee_code, status)
select
  c.id,
  b.id,
  u.id,
  'TX-' || right(u.phone, 3),
  'ACTIVE'
from c cross join b
join identity.users u on u.company_id = c.id and u.phone like '+84900001%'
on conflict (user_id) do nothing;

with c as (select id from shared.companies where code = 'ANL')
insert into fleet.compliance_documents (
  company_id, owner_type, owner_id, doc_type, doc_no, issued_on, expires_on, license_classes, license_scheme
)
select
  d.company_id,
  'DRIVER',
  d.id,
  'DRIVER_LICENSE',
  'GPLX-' || coalesce(d.employee_code, left(d.id::text, 8)),
  date '2025-02-01',
  date '2030-02-01',
  case (abs(hashtext(d.id::text)) % 4)
    when 0 then array['C1']
    when 1 then array['C']
    when 2 then array['CE']
    else array['FC']
  end,
  case (abs(hashtext(d.id::text)) % 4)
    when 3 then 'LEGACY_2017'
    else 'LAW_2024'
  end
from fleet.drivers d
where d.company_id = (select id from c)
  and not exists (
    select 1 from fleet.compliance_documents cd
    where cd.company_id = d.company_id and cd.owner_type = 'DRIVER' and cd.owner_id = d.id and cd.doc_type = 'DRIVER_LICENSE'
  );

-- 6. 40 khách hàng, 40 bên gửi/nhận, 40 hợp đồng (MDM-04, MDM-05)
with c as (select id from shared.companies where code = 'ANL'),
     seq as (select generate_series(1, 40) as n)
insert into masterdata.customers (
  company_id, code, name, tax_code, contact_name, contact_phone,
  pickup_min_photos, delivery_min_photos, signature_required, paperwork_required
)
select
  c.id,
  'KH-' || lpad(seq.n::text, 3, '0'),
  'Công ty Khách hàng Giả lập ' || lpad(seq.n::text, 2, '0'),
  '0319000' || lpad(seq.n::text, 3, '0'),
  'Liên hệ KH ' || lpad(seq.n::text, 2, '0'),
  '+84900002' || lpad(seq.n::text, 3, '0'),
  0,
  1,
  (seq.n % 3 = 0),
  (seq.n % 2 = 0)
from c, seq
on conflict (company_id, code) do nothing;

with c as (select id from shared.companies where code = 'ANL')
insert into masterdata.parties (company_id, customer_id, code, name, kind, contact_name, contact_phone)
select
  cust.company_id,
  cust.id,
  'KHO-' || cust.code,
  'Kho chính ' || cust.name,
  case (abs(hashtext(cust.code)) % 4)
    when 0 then 'WAREHOUSE'
    when 1 then 'FACTORY'
    when 2 then 'DEALER'
    else 'STORE'
  end,
  cust.contact_name,
  cust.contact_phone
from masterdata.customers cust
where cust.company_id = (select id from c)
  and cust.code like 'KH-%'
  and not exists (
    select 1 from masterdata.parties p
    where p.company_id = cust.company_id and p.customer_id = cust.id and p.code = 'KHO-' || cust.code
  );

with c as (select id from shared.companies where code = 'ANL')
insert into masterdata.contracts (
  company_id, customer_id, code, valid_from, period_type, period_anchor_day, assignment_rule, statement_template
)
select
  cust.company_id,
  cust.id,
  'HD-' || cust.code,
  date '2026-01-01',
  case (abs(hashtext(cust.code)) % 3)
    when 0 then 'MONTH'
    when 1 then 'SEMI_MONTH'
    else 'WEEK'
  end,
  1,
  'LAST_DELIVERY_DONE',
  'STANDARD'
from masterdata.customers cust
where cust.company_id = (select id from c)
  and cust.code like 'KH-%'
on conflict (company_id, code) do nothing;

-- 7. 300 địa điểm giả lập quanh TP.HCM (MDM-06)
with c as (select id from shared.companies where code = 'ANL'),
     parties_ranked as (
       select id, row_number() over (order by code) as rn, count(*) over () as cnt
       from masterdata.parties
       where company_id = (select id from c) and code like 'KHO-KH-%'
     ),
     seq as (select generate_series(1, 300) as n)
insert into masterdata.locations (
  company_id, party_id, name, address_text, geo, geofence_radius_m, geocode_provider, geocoded_at
)
select
  c.id,
  pr.id,
  'Điểm giao nhận giả lập #' || lpad(seq.n::text, 3, '0'),
  'Đường giả lập số ' || seq.n || ', TP.HCM',
  ST_SetSRID(
    ST_MakePoint(
      106.55 + ((seq.n * 37) % 300) * 0.001,
      10.65 + ((seq.n * 53) % 300) * 0.001
    ),
    4326
  )::geography,
  200,
  'seed',
  now()
from c, seq
left join parties_ranked pr on pr.rn = ((seq.n - 1) % greatest(pr.cnt, 1)) + 1
where not exists (
  select 1 from masterdata.locations loc
  where loc.company_id = c.id and loc.name = 'Điểm giao nhận giả lập #' || lpad(seq.n::text, 3, '0')
);

-- 8. Demo cho app tài xế (P09-T06): thông tin trên giấy vận tải và một chuyến đã gửi cho Demo Tài Xế 00.
-- Mọi giá trị đều giả lập.
update shared.companies
set transport_license_no = coalesce(transport_license_no, 'DEMO-GPKD-0001'),
    address_text = coalesce(address_text, 'Số 1 Đường Giả Lập, TP. Thủ Đức, TP.HCM'),
    phone = coalesce(phone, '+842800000000')
where code = 'ANL';

insert into fleet.drivers (company_id, branch_id, user_id, employee_code, status)
select u.company_id, b.id, u.id, 'TX-000', 'ACTIVE'
from identity.users u
join shared.branches b on b.company_id = u.company_id and b.code = 'HCM'
where u.phone = '+84900000005'
on conflict (user_id) do nothing;

with c as (select id from shared.companies where code = 'ANL'),
cust as (
  select cu.id, ct.id as contract_id
  from masterdata.customers cu
  join masterdata.contracts ct on ct.customer_id = cu.id and ct.code = 'HD-' || cu.code
  where cu.company_id = (select id from c) and cu.code = 'KH-001'
),
new_order as (
  insert into ordering.orders (
    company_id, branch_id, code, type, customer_id, contract_id, source_channel, cargo_description,
    total_weight_kg, total_packages, status
  )
  select c.id,
    (select b.id from shared.branches b where b.company_id = c.id and b.code = 'HCM'),
    'DH-DEMO-0001', 'DELIVERY', cust.id, cust.contract_id, 'PHONE', 'Thùng carton (hàng giả lập)',
    1000, 40, 'ASSIGNED'
  from c, cust
  where not exists (select 1 from ordering.orders o where o.company_id = c.id and o.code = 'DH-DEMO-0001')
  returning id, company_id, branch_id
),
new_points as (
  insert into ordering.order_points (
    company_id, order_id, seq, type, address_text, geo, contact_name, contact_phone, status
  )
  select o.company_id, o.id, p.seq, p.type, p.address,
    ST_SetSRID(ST_MakePoint(p.lng, p.lat), 4326)::geography, p.contact, p.phone, 'PLANNED'
  from new_order o
  cross join (values
    (1, 'PICKUP', 'Kho giả lập A, TP. Thủ Đức', 10.85, 106.77, 'Liên hệ kho A', '+84900003001'),
    (2, 'DELIVERY', 'Đại lý giả lập B, Bình Dương', 10.93, 106.71, 'Liên hệ đại lý B', '+84900003002')
  ) as p(seq, type, address, lat, lng, contact, phone)
  returning id, company_id, order_id, seq, type, address_text, geo
),
new_trip as (
  insert into dispatch.trips (
    company_id, branch_id, code, kind, status, vehicle_id, driver_id, driver_user_id,
    planned_start_at, planned_end_at, dispatched_at
  )
  select o.company_id, o.branch_id, 'CX-DEMO-0001', 'OWN', 'DISPATCHED', v.id, d.id, d.user_id,
    date_trunc('day', now()) + interval '1 day 1 hour',
    date_trunc('day', now()) + interval '1 day 10 hours',
    now()
  from new_order o
  join identity.users u on u.phone = '+84900000005'
  join fleet.drivers d on d.user_id = u.id
  join fleet.vehicles v on v.company_id = o.company_id and v.plate_normalized = '51C90003'
  returning id, company_id
),
new_stops as (
  insert into dispatch.stops (company_id, trip_id, seq, address_text, geo, geofence_radius_m)
  select t.company_id, t.id, p.seq, p.address_text, p.geo, 200
  from new_trip t cross join new_points p
  returning id, company_id, seq
)
insert into dispatch.stop_tasks (
  company_id, stop_id, order_id, order_point_id, required_photos, recipient_name_required
)
select s.company_id, s.id, p.order_id, p.id,
  case when p.type = 'DELIVERY' then 1 else 0 end,
  p.type = 'DELIVERY'
from new_stops s
join new_points p on p.seq = s.seq;

-- Như luồng thật: điểm của đơn nhớ chuyến đang chở (Đ-29), và chuyến có lịch sử gán, gửi (Đ-05)
update ordering.order_points p
set trip_id = (select t.id from dispatch.trips t where t.company_id = p.company_id and t.code = 'CX-DEMO-0001')
where p.trip_id is null
  and p.order_id = (select o.id from ordering.orders o where o.company_id = p.company_id and o.code = 'DH-DEMO-0001');

insert into dispatch.trip_assignments (company_id, trip_id, action, vehicle_id, driver_id, occurred_at)
select t.company_id, t.id, a.action, t.vehicle_id, t.driver_id, t.dispatched_at
from dispatch.trips t
cross join (values ('ASSIGNED'), ('DISPATCHED')) as a(action)
where t.code = 'CX-DEMO-0001'
  and not exists (
    select 1 from dispatch.trip_assignments x where x.trip_id = t.id and x.action = a.action
  );

-- Nhà xe thuê ngoài giả lập (MDM-07) cho luồng chuyến thuê ngoài, nhập bù và bảng kê (DSP-05, DSP-06, RPT-01)
with c as (select id from shared.companies where code = 'ANL')
insert into masterdata.carriers (company_id, code, name, contact_name, contact_phone)
select c.id, n.code, n.name, n.contact, n.phone
from c
cross join (values
  ('NX-DEMO-01', 'Nhà xe giả lập 01', 'Liên hệ nhà xe 01', '+84900004001'),
  ('NX-DEMO-02', 'Nhà xe giả lập 02', 'Liên hệ nhà xe 02', '+84900004002')
) as n(code, name, contact, phone)
on conflict (company_id, code) do nothing;

update identity.authz_policy_version set version = version + 1, updated_at = now() where id = 1;

commit;
