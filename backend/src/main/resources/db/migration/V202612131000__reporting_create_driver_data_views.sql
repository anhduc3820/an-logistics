-- Xuất dữ liệu của một tài xế (DRIVER_DATA_ZIP, tab 7 § Dữ liệu cá nhân, P17-T02).
-- Khác các view báo cáo vận hành: các view này CÓ dữ liệu cá nhân (họ tên, số điện thoại, toạ độ), nên chỉ tms_app
-- (use case có quyền user.manage) đọc được; thu hồi quyền của tms_readonly. Vẫn là ngoại lệ JOIN xuyên schema duy nhất.

create view reporting.v_driver_data_profile as
select d.id as driver_id,
       d.company_id,
       d.employee_code,
       d.status,
       d.created_at,
       u.full_name,
       u.phone
from fleet.drivers d
join identity.users u on u.id = d.user_id;

create view reporting.v_driver_data_documents as
select d.id as driver_id,
       c.company_id,
       c.doc_type,
       c.doc_no,
       c.issued_on,
       c.expires_on,
       c.license_classes,
       c.archived_at
from fleet.drivers d
join fleet.compliance_documents c on c.owner_type = 'DRIVER' and c.owner_id = d.id;

create view reporting.v_driver_data_trips as
select t.driver_id,
       t.company_id,
       t.id as trip_id,
       t.code,
       t.status,
       t.started_at,
       t.completed_at
from dispatch.trips t
where t.driver_id is not null;

-- vị trí điện thoại của tài xế: location_points.driver_id giữ user id (tab 3 § Vị trí)
create view reporting.v_driver_data_locations as
select d.id as driver_id,
       p.company_id,
       p.trip_id,
       p.recorded_at,
       ST_Y(p.geo::geometry) as latitude,
       ST_X(p.geo::geometry) as longitude,
       p.accuracy_m
from fleet.drivers d
join tracking.location_points p on p.driver_id = d.user_id and p.source = 'PHONE';

create view reporting.v_driver_data_consents as
select d.id as driver_id,
       c.company_id,
       c.policy_version,
       c.granted_at,
       c.withdrawn_at
from fleet.drivers d
join identity.consents c on c.user_id = d.user_id;

revoke select on reporting.v_driver_data_profile, reporting.v_driver_data_documents, reporting.v_driver_data_trips,
  reporting.v_driver_data_locations, reporting.v_driver_data_consents from tms_readonly;
