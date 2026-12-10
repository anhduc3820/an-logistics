-- View chỉ đọc cho báo cáo vận hành (RPT-03, tab 2 § Chỉ số vận hành, Đ-44).
-- Đây là ngoại lệ duy nhất được JOIN xuyên schema (tab 1 § Nguyên tắc 3). View chạy bằng quyền tms_owner nên
-- tms_readonly đọc được số liệu tổng hợp mà không đọc được bảng gốc. View không chứa số điện thoại hay toạ độ.
-- business_date là ngày theo giờ Việt Nam; chỉ số loại chuyến và đơn đã huỷ.

-- Nền chung: xe và tài xế của mọi chuyến chưa huỷ (chuyến thuê ngoài lấy biển số, tên tài xế của nhà vận tải)
create view reporting.v_trip_dims as
select t.id as trip_id,
       t.company_id,
       t.kind,
       t.status,
       coalesce(t.vehicle_id::text, t.carrier_plate) as vehicle_key,
       coalesce(v.plate, t.carrier_plate) as vehicle_plate,
       coalesce(t.driver_id::text, t.carrier_driver_name) as driver_key,
       coalesce(u.full_name, t.carrier_driver_name) as driver_name,
       (t.completed_at at time zone 'Asia/Ho_Chi_Minh')::date as completed_date
from dispatch.trips t
left join fleet.vehicles v on v.id = t.vehicle_id
left join fleet.drivers d on d.id = t.driver_id
left join identity.users u on u.id = d.user_id
where t.status <> 'CANCELLED';

-- Ngoại lệ của chuyến đã hoàn thành: StopIssue, Incident, cờ bất thường
create view reporting.v_exceptions as
select x.trip_id,
       d.company_id,
       d.completed_date as business_date,
       d.vehicle_key,
       d.driver_key,
       x.exception_type,
       x.reason_code
from (select trip_id, issue_type as exception_type, reason_code
      from execution.stop_issues
      union all
      select trip_id, 'INCIDENT', case when is_sos then 'SOS' else incident_type end
      from execution.incidents
      where trip_id is not null
      union all
      select trip_id, 'ODOMETER_ANOMALY', null
      from execution.billable_facts
      where 'odometer_anomaly' = any(flags)
      union all
      select trip_id, 'GEOFENCE_MISMATCH', null
      from dispatch.stops
      where geofence_mismatch and status not in ('CANCELLED', 'TRANSFERRED')) x
join reporting.v_trip_dims d on d.trip_id = x.trip_id
where d.status = 'COMPLETED';

-- Một dòng mỗi chuyến đã hoàn thành
create view reporting.v_trips as
select d.trip_id,
       d.company_id,
       d.completed_date as business_date,
       coalesce((t.started_at at time zone 'Asia/Ho_Chi_Minh')::date, d.completed_date) as started_date,
       d.kind,
       d.vehicle_key,
       d.vehicle_plate,
       d.driver_key,
       d.driver_name,
       t.odometer_start_km is not null
           and t.odometer_end_km is not null
           and exists (select 1
                       from execution.driver_events e
                       join execution.proofs p on p.event_id = e.id and p.kind = 'ODOMETER_PHOTO'
                       where e.trip_id = t.id and e.type = 'TRIP_STARTED')
           and exists (select 1
                       from execution.driver_events e
                       join execution.proofs p on p.event_id = e.id and p.kind = 'ODOMETER_PHOTO'
                       where e.trip_id = t.id and e.type = 'TRIP_COMPLETED')
           and not exists (select 1
                           from execution.billable_facts f
                           where f.trip_id = t.id and 'odometer_anomaly' = any(f.flags)) as km_valid,
       exists (select 1
               from dispatch.stops s
               where s.trip_id = t.id
                 and s.status not in ('CANCELLED', 'TRANSFERRED')
                 and (s.backfilled
                      or exists (select 1 from dispatch.stop_tasks st where st.stop_id = s.id and st.backfilled)))
           as backfilled,
       exists (select 1 from reporting.v_exceptions x where x.trip_id = t.id) as has_exception,
       (select f.value_numeric
        from execution.billable_facts f
        where f.trip_id = t.id and f.order_id is null and f.stop_id is null and f.fact_type = 'TOTAL_KM') as total_km,
       (select f.value_numeric
        from execution.billable_facts f
        where f.trip_id = t.id and f.order_id is null and f.stop_id is null and f.fact_type = 'EMPTY_KM') as empty_km
from reporting.v_trip_dims d
join dispatch.trips t on t.id = d.trip_id
where d.status = 'COMPLETED';

-- Khách có hàng trên chuyến đã hoàn thành (một chuyến chở nhiều khách tính cho từng khách)
create view reporting.v_trip_customers as
select distinct d.trip_id,
                d.company_id,
                d.completed_date as business_date,
                o.customer_id,
                c.name as customer_name
from reporting.v_trip_dims d
join dispatch.stops s on s.trip_id = d.trip_id and s.status not in ('CANCELLED', 'TRANSFERRED')
join dispatch.stop_tasks st on st.stop_id = s.id and st.status not in ('CANCELLED', 'TRANSFERRED')
join ordering.orders o on o.id = st.order_id and o.status <> 'CANCELLED'
join masterdata.customers c on c.id = o.customer_id
where d.status = 'COMPLETED';

-- Việc giao đã xong, kèm cờ đủ bằng chứng theo yêu cầu đã chép lúc gửi chuyến (Đ-24).
-- Chuyến đã chuyển xe vẫn giữ các việc nó đã làm xong.
create view reporting.v_delivery_tasks as
select st.id as stop_task_id,
       d.trip_id,
       d.company_id,
       coalesce(d.completed_date, (st.completed_at at time zone 'Asia/Ho_Chi_Minh')::date) as business_date,
       d.vehicle_key,
       d.vehicle_plate,
       d.driver_key,
       d.driver_name,
       o.customer_id,
       c.name as customer_name,
       (select count(*) filter (where p.kind = 'PHOTO') >= st.required_photos
                   and (not st.signature_required or count(*) filter (where p.kind = 'SIGNATURE') > 0)
                   and (not st.document_photo_required or count(*) filter (where p.kind = 'DOCUMENT_PHOTO') > 0)
        from execution.proofs p
        where p.stop_task_id = st.id)
           and (not st.recipient_name_required or coalesce(btrim(st.recipient_name), '') <> '') as evidence_complete
from reporting.v_trip_dims d
join dispatch.stops s on s.trip_id = d.trip_id
join dispatch.stop_tasks st on st.stop_id = s.id and st.status = 'DONE'
join ordering.order_points op on op.id = st.order_point_id and op.type = 'DELIVERY'
join ordering.orders o on o.id = st.order_id and o.status <> 'CANCELLED'
join masterdata.customers c on c.id = o.customer_id
where d.status in ('COMPLETED', 'TRANSFERRED');

-- Điểm dừng đã đến, một dòng mỗi (điểm, khách): đếm theo điểm thì dùng count(distinct stop_id).
-- Khung giờ của điểm là phần giao các khung của những việc tại điểm; dung sai áp ở truy vấn.
create view reporting.v_stop_times as
select s.id as stop_id,
       d.trip_id,
       d.company_id,
       coalesce(d.completed_date, (s.arrived_at at time zone 'Asia/Ho_Chi_Minh')::date) as business_date,
       d.vehicle_key,
       d.vehicle_plate,
       d.driver_key,
       d.driver_name,
       o.customer_id,
       c.name as customer_name,
       s.location_id,
       l.name as location_name,
       s.arrived_at,
       w.window_from,
       w.window_to,
       -- chuyến đã chuyển xe không có BillableFact: tính từ mốc của điểm, cùng công thức với execution
       case when d.status = 'TRANSFERRED'
                then round(floor(extract(epoch from s.work_started_at - s.arrived_at)) / 60, 3)
            else (select f.value_numeric
                  from execution.billable_facts f
                  where f.trip_id = d.trip_id and f.stop_id = s.id and f.order_id is null
                    and f.fact_type = 'WAIT_MIN') end as wait_min,
       case when d.status = 'TRANSFERRED'
                then round(floor(extract(epoch from
                         (select max(t3.completed_at)
                          from dispatch.stop_tasks t3
                          where t3.stop_id = s.id and t3.status not in ('CANCELLED', 'TRANSFERRED'))
                         - s.work_started_at)) / 60, 3)
            else (select f.value_numeric
                  from execution.billable_facts f
                  where f.trip_id = d.trip_id and f.stop_id = s.id and f.order_id is null
                    and f.fact_type = 'HANDLING_MIN') end as handling_min
from reporting.v_trip_dims d
join dispatch.stops s on s.trip_id = d.trip_id and s.arrived_at is not null
    and s.status not in ('CANCELLED', 'TRANSFERRED')
join dispatch.stop_tasks st on st.stop_id = s.id and st.status not in ('CANCELLED', 'TRANSFERRED')
join ordering.orders o on o.id = st.order_id and o.status <> 'CANCELLED'
join masterdata.customers c on c.id = o.customer_id
left join masterdata.locations l on l.id = s.location_id
cross join lateral (select max(op.window_from) as window_from, min(op.window_to) as window_to
                    from dispatch.stop_tasks t2
                    join ordering.order_points op on op.id = t2.order_point_id
                    where t2.stop_id = s.id and t2.status not in ('CANCELLED', 'TRANSFERRED')) w
where d.status in ('COMPLETED', 'TRANSFERRED')
group by s.id, d.status, d.trip_id, d.company_id, d.completed_date, d.vehicle_key, d.vehicle_plate, d.driver_key,
         d.driver_name, o.customer_id, c.name, s.location_id, l.name, s.arrived_at, w.window_from, w.window_to;

-- Đơn đã kết thúc (đơn cha đã tách không tính, các đơn con tính)
create view reporting.v_orders as
select o.id as order_id,
       o.company_id,
       o.customer_id,
       c.name as customer_name,
       (coalesce(done.last_task_at, o.updated_at) at time zone 'Asia/Ho_Chi_Minh')::date as business_date,
       o.status = 'DONE'
           and not exists (select 1
                           from ordering.order_points p
                           where p.order_id = o.id and p.type = 'DELIVERY' and p.attempt_no > 1)
           as first_attempt_success,
       exists (select 1
               from ordering.order_points p
               join ordering.order_points prev on prev.id = p.previous_point_id
               where p.order_id = o.id and prev.failure_party = 'CUSTOMER') as customer_rescheduled,
       o.paperwork_required and o.status in ('DONE', 'DONE_WITH_ISSUES') as paperwork_required,
       coalesce(pw.received_at <= done.last_delivery_at + interval '7 days', false) as paperwork_on_time
from ordering.orders o
join masterdata.customers c on c.id = o.customer_id
cross join lateral (select max(st.completed_at) as last_task_at,
                           max(st.completed_at) filter (where op.type = 'DELIVERY') as last_delivery_at
                    from dispatch.stop_tasks st
                    join ordering.order_points op on op.id = st.order_point_id
                    where st.order_id = o.id and st.status in ('DONE', 'DONE_WITH_ISSUES', 'FAILED')) done
left join documents.paperwork pw on pw.order_id = o.id
where o.status in ('DONE', 'DONE_WITH_ISSUES', 'FAILED')
  and not exists (select 1 from ordering.orders child where child.parent_order_id = o.id);

-- Thời gian điều phối: lần gửi chuyến đầu tiên của đơn trừ lúc tạo đơn. Lấy từ lịch sử gán vì thu hồi, từ chối
-- xoá dispatched_at; việc xếp thêm vào chuyến đã gửi tính từ lúc xếp; xe thuê ngoài tính từ lúc xuất phát.
create view reporting.v_dispatch_times as
select o.id as order_id,
       o.company_id,
       o.customer_id,
       (first.dispatched_at at time zone 'Asia/Ho_Chi_Minh')::date as business_date,
       round((extract(epoch from first.dispatched_at - o.created_at) / 60)::numeric, 1) as dispatch_minutes
from ordering.orders o
cross join lateral (select min(coalesce(
                               (select min(a.occurred_at)
                                from dispatch.trip_assignments a
                                where a.trip_id = t.id and a.action = 'DISPATCHED'
                                  and a.occurred_at >= st.created_at),
                               case when t.dispatched_at is not null
                                        then greatest(t.dispatched_at, st.created_at)
                                    when t.kind = 'OUTSOURCED' and t.started_at is not null
                                        then greatest(t.started_at, st.created_at) end)) as dispatched_at
                    from dispatch.stop_tasks st
                    join dispatch.stops s on s.id = st.stop_id
                    join dispatch.trips t on t.id = s.trip_id
                    where st.order_id = o.id and st.status <> 'CANCELLED' and t.status <> 'CANCELLED') first
where o.status <> 'CANCELLED'
  and first.dispatched_at is not null;

-- Độ tin cậy dữ liệu, chuyến xe công ty đã hoàn thành
create view reporting.v_data_reliability as
select t.id as trip_id,
       t.company_id,
       (t.completed_at at time zone 'Asia/Ho_Chi_Minh')::date as business_date,
       ceil(extract(epoch from t.completed_at - t.started_at) / 60)::bigint as running_minutes,
       (select count(distinct date_trunc('minute', lp.recorded_at))
        from tracking.location_points lp
        where lp.vehicle_id = t.vehicle_id
          and lp.source = 'DEVICE'
          and lp.recorded_at >= t.started_at
          and lp.recorded_at < t.completed_at) as device_position_minutes,
       ev.events_total,
       ev.events_synced_2min
from dispatch.trips t
cross join lateral (select count(*) as events_total,
                           count(*) filter (where e.server_time - e.device_time <= interval '2 minutes')
                               as events_synced_2min
                    from execution.driver_events e
                    where e.trip_id = t.id and e.source = 'DRIVER_APP') ev
where t.kind = 'OWN'
  and t.status = 'COMPLETED'
  and t.started_at is not null;

-- Đội xe đang dùng, mẫu số của chỉ số sử dụng xe
create view reporting.v_fleet as
select id as vehicle_id, company_id
from fleet.vehicles
where kind in ('TRUCK', 'TRACTOR') and archived_at is null;
