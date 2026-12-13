-- Dữ liệu giả lập một năm (P17-T03, tab 9 § Dữ liệu giả lập): mặc định 250 chuyến/ngày trong 365 ngày, mỗi chuyến
-- có một đơn, một điểm giao, một việc giao; và vị trí thiết bị của đội xe mỗi 15 giây trong 10 giờ/ngày, chạy giữa
-- hai địa điểm của danh mục (nội suy tuyến, KHÔNG phải đường đi thật). Mọi mã bắt đầu bằng `SIM-`.
-- Cần chạy seed.sql trước (xe, tài xế, khách, địa điểm). Phải chạy bằng tài khoản chủ bảng (tms_owner) vì cần tạo
-- phân vùng vị trí của các tháng đã qua. Biến psql tuỳ chọn: -v days=365 -v trips_per_day=250 -v position_days=365.
-- Không chạy lại khi đã có dữ liệu SIM-*: chạy seed-year-clean.sql trước.

\if :{?days} \else \set days 365 \endif
\if :{?trips_per_day} \else \set trips_per_day 250 \endif
\if :{?position_days} \else \set position_days :days \endif
\set ON_ERROR_STOP on
\timing on

begin;

-- psql không thay biến bên trong thân $$...$$, nên chuyển qua tham số phiên
select set_config('sim.position_days', :'position_days', true);

do $$
begin
  if exists (select 1 from dispatch.trips where code like 'SIM-%') then
    raise exception 'Đã có dữ liệu giả lập SIM-*: chạy ops/seed/seed-year-clean.sql trước';
  end if;
end $$;

create temp table sim_company as select id from shared.companies where code = 'ANL';
create temp table sim_veh as
  select row_number() over (order by plate) as rn, id
  from fleet.vehicles
  where kind in ('TRUCK', 'TRACTOR') and archived_at is null
  order by plate limit 30;
create temp table sim_drv as
  select row_number() over (order by employee_code, id) as rn, id
  from fleet.drivers where archived_at is null order by employee_code, id limit 30;
create temp table sim_cus as
  select row_number() over (order by code) as rn, id from masterdata.customers where archived_at is null;
create temp table sim_loc as
  select row_number() over (order by name, id) as rn, id, geo from masterdata.locations;

do $$
begin
  if (select count(*) from sim_veh) = 0 or (select count(*) from sim_drv) = 0
     or (select count(*) from sim_cus) = 0 or (select count(*) from sim_loc) < 2 then
    raise exception 'Thiếu xe, tài xế, khách hoặc địa điểm: chạy ops/seed/run.sh trước';
  end if;
end $$;

-- Một dòng cho mỗi chuyến, mã định danh sinh một lần để các bảng nối được với nhau
create temp table sim_trips as
select uuidv7() as trip_id, uuidv7() as order_id, uuidv7() as pickup_id, uuidv7() as point_id,
       uuidv7() as stop_id, uuidv7() as task_id,
       d::date as day, n,
       'SIM-' || to_char(d, 'YYMMDD') || '-' || lpad(n::text, 3, '0') as code,
       v.id as vehicle_id, dr.id as driver_id, c.id as customer_id,
       ((d::date + time '06:00') at time zone 'Asia/Ho_Chi_Minh') + (n - 1) * interval '2 minutes' as started_at
from generate_series(current_date - :days::int, current_date - 1, interval '1 day') d
cross join generate_series(1, :trips_per_day::int) n
join sim_veh v on v.rn = 1 + (n - 1) % (select count(*) from sim_veh)
join sim_drv dr on dr.rn = 1 + (n - 1) % (select count(*) from sim_drv)
join sim_cus c on c.rn = 1 + (n * 7 + extract(doy from d)::int) % (select count(*) from sim_cus);

insert into ordering.orders (id, company_id, code, type, customer_id, source_channel, status, created_at)
select t.order_id, (select id from sim_company), 'SIM-ORD-' || t.code, 'DELIVERY', t.customer_id, 'PHONE', 'DONE',
       t.started_at - interval '1 day'
from sim_trips t;

insert into ordering.order_points (id, company_id, order_id, seq, type, window_from, window_to)
select t.pickup_id, (select id from sim_company), t.order_id, 1, 'PICKUP', t.started_at, t.started_at + interval '2 hours'
from sim_trips t
union all
select t.point_id, (select id from sim_company), t.order_id, 2, 'DELIVERY',
       t.started_at + interval '30 minutes', t.started_at + interval '3 hours'
from sim_trips t;

insert into dispatch.trips (id, company_id, code, kind, status, vehicle_id, driver_id, dispatched_at, started_at,
                            completed_at, odometer_start_km, odometer_end_km)
select t.trip_id, (select id from sim_company), t.code, 'OWN', 'COMPLETED', t.vehicle_id, t.driver_id,
       t.started_at - interval '1 hour', t.started_at, t.started_at + interval '90 minutes',
       1000 + t.n, 1000 + t.n + 40
from sim_trips t;

insert into dispatch.stops (id, company_id, trip_id, seq, status, arrived_at)
select t.stop_id, (select id from sim_company), t.trip_id, 1, 'DONE', t.started_at + interval '60 minutes'
from sim_trips t;

insert into dispatch.stop_tasks (id, company_id, stop_id, order_id, order_point_id, status, completed_at,
                                 required_photos, signature_required, recipient_name_required, recipient_name)
select t.task_id, (select id from sim_company), t.stop_id, t.order_id, t.point_id, 'DONE',
       t.started_at + interval '70 minutes', 1, false, true, 'Người nhận giả lập'
from sim_trips t;

insert into execution.billable_facts (id, company_id, trip_id, fact_type, value_numeric)
select uuidv7(), (select id from sim_company), t.trip_id, 'TOTAL_KM', 40 from sim_trips t;

-- Vị trí thiết bị: phân vùng tháng cho các tháng đã qua (cần quyền chủ bảng)
do $$
declare
  m date := date_trunc('month', current_date - current_setting('sim.position_days')::int)::date;
  last_month date := date_trunc('month', current_date)::date;
  part text;
begin
  while m <= last_month loop
    part := 'location_points_y' || to_char(m, 'YYYY') || 'm' || to_char(m, 'MM');
    if to_regclass('tracking.' || part) is null then
      execute format('create table tracking.%I partition of tracking.location_points for values from (%L) to (%L)',
                     part, m::timestamptz, (m + interval '1 month')::timestamptz);
    end if;
    m := (m + interval '1 month')::date;
  end loop;
end $$;

insert into tracking.location_points (company_id, vehicle_id, source, recorded_at, geo, speed_kmh)
select (select id from sim_company), v.id, 'DEVICE', pos.ts,
       ST_LineInterpolatePoint(ST_MakeLine(a.geo::geometry, b.geo::geometry), pos.tri)::geography, 40
from generate_series(current_date - :position_days::int, current_date - 1, interval '1 day') d
cross join sim_veh v
join sim_loc a on a.rn = 1 + (v.rn - 1) % (select count(*) from sim_loc)
join sim_loc b on b.rn = 1 + (v.rn + 6) % (select count(*) from sim_loc)
cross join lateral (
  select ((d::date + time '06:00') at time zone 'Asia/Ho_Chi_Minh') + k * interval '15 seconds' as ts,
         abs(((k % 480) / 240.0) - 1) as tri
  from generate_series(0, 2399) k
) pos;

commit;

analyze ordering.orders, ordering.order_points, dispatch.trips, dispatch.stops, dispatch.stop_tasks,
        execution.billable_facts, tracking.location_points;
