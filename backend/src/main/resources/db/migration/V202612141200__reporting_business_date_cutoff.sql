-- Đ-48: ngày của báo cáo là ngày nghiệp vụ, cắt lúc business_day.cutoff_time (RPT-03, BR-23).
-- security definer: hàm gọi trong view chạy bằng quyền người đọc, mà tms_readonly không đọc được settings.
create function reporting.business_date(p_company uuid, p_at timestamptz) returns date
language sql stable security definer set search_path = '' as $$
  select ((p_at at time zone 'Asia/Ho_Chi_Minh')
          - coalesce((select (s.value #>> '{}')::interval
                      from settings.settings s
                      where s.company_id = p_company and s.key = 'business_day.cutoff_time'),
                     interval '4 hours'))::date
$$;

create or replace view reporting.v_trip_dims as
select t.id as trip_id,
       t.company_id,
       t.kind,
       t.status,
       coalesce(t.vehicle_id::text, t.carrier_plate) as vehicle_key,
       coalesce(v.plate, t.carrier_plate) as vehicle_plate,
       coalesce(t.driver_id::text, t.carrier_driver_name) as driver_key,
       coalesce(u.full_name, t.carrier_driver_name) as driver_name,
       reporting.business_date(t.company_id, t.completed_at) as completed_date
from dispatch.trips t
left join fleet.vehicles v on v.id = t.vehicle_id
left join fleet.drivers d on d.id = t.driver_id
left join identity.users u on u.id = d.user_id
where t.status <> 'CANCELLED';

create or replace view reporting.v_trips as
select d.trip_id,
       d.company_id,
       d.completed_date as business_date,
       coalesce(reporting.business_date(t.company_id, t.started_at), d.completed_date) as started_date,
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

create or replace view reporting.v_delivery_tasks as
select st.id as stop_task_id,
       d.trip_id,
       d.company_id,
       coalesce(d.completed_date, reporting.business_date(d.company_id, st.completed_at)) as business_date,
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

create or replace view reporting.v_stop_times as
select s.id as stop_id,
       d.trip_id,
       d.company_id,
       coalesce(d.completed_date, reporting.business_date(d.company_id, s.arrived_at)) as business_date,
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

create or replace view reporting.v_dispatch_times as
select o.id as order_id,
       o.company_id,
       o.customer_id,
       reporting.business_date(o.company_id, first.dispatched_at) as business_date,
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

create or replace view reporting.v_data_reliability as
select t.id as trip_id,
       t.company_id,
       reporting.business_date(t.company_id, t.completed_at) as business_date,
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

create or replace view reporting.v_orders as
select o.id as order_id,
       o.company_id,
       o.customer_id,
       c.name as customer_name,
       reporting.business_date(o.company_id, coalesce(done.last_task_at, o.updated_at)) as business_date,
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
       coalesce(pw.received_at <= done.last_delivery_at
                + make_interval(days => coalesce((select (s.value #>> '{}')::int
                                                  from settings.settings s
                                                  where s.company_id = o.company_id
                                                    and s.key = 'paperwork.on_time_days'), 1)),
                false) as paperwork_on_time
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
