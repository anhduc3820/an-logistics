-- Giờ ca theo tài xế (RPT-03, Đ-48 điểm 6): một dòng một ca, ngày nghiệp vụ tính theo giờ mở ca và
-- business_day.cutoff_time. Ca đang mở có ended_at trống. Có họ tên tài xế nên chỉ tms_app (use case báo cáo) đọc.
create view reporting.v_shifts as
select s.id as shift_id,
       s.company_id,
       s.driver_user_id,
       u.full_name as driver_name,
       s.started_at,
       s.ended_at,
       s.end_reason,
       reporting.business_date(s.company_id, s.started_at) as business_date
from execution.shifts s
join identity.users u on u.id = s.driver_user_id;
