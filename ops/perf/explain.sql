-- EXPLAIN (ANALYZE, BUFFERS) cho các truy vấn của màn hình chính, chạy trên dữ liệu một năm (P17-T03).
-- Cách chạy: sau khi nạp `ops/seed/run.sh --days=365`:
--   psql "$DATABASE_URL" -f ops/perf/explain.sql > explain.out
-- Câu SQL chép từ mã (OrderStore, DispatchBoardQuery, TrackingLocationStore, StatementStore, ReportQueries); khi mã
-- đổi thì cập nhật file này. Mục tiêu: mỗi câu dưới ~100 ms trên máy mức A; chậm hơn thì thêm chỉ mục bằng migration mới.
\set ON_ERROR_STOP on
\timing on

select id as company_id from shared.companies where code = 'ANL' \gset

\echo '== 1. Danh sách đơn (OrderStore.list: 50 đơn mới nhất)'
explain (analyze, buffers)
select * from ordering.orders
where company_id = :'company_id' order by created_at desc, id desc limit 50;

\echo '== 2. Danh sách đơn lọc theo trạng thái và khách'
explain (analyze, buffers)
select * from ordering.orders
where company_id = :'company_id' and status = 'UNASSIGNED'
  and customer_id = (select id from masterdata.customers order by code limit 1)
order by created_at desc, id desc limit 50;

\echo '== 3. Tìm đơn theo mã (trgm)'
explain (analyze, buffers)
select id, code from ordering.orders where company_id = :'company_id' and code ilike '%SIM-ORD-2%' limit 50;

\echo '== 4. Bảng điều phối (DispatchBoardQuery.TRIPS_SQL, 1 ngày)'
explain (analyze, buffers)
select t.id, t.code, t.status, t.vehicle_id, t.trailer_id, t.driver_id, t.planned_start_at,
       t.planned_end_at, t.first_seen_at, t.version, c.stop_count, c.finished_count, n.address_text as next_address
from dispatch.trips t
cross join lateral (
    select count(*) filter (where s.status <> 'CANCELLED') as stop_count,
           count(*) filter (where s.status in ('DONE','DONE_WITH_ISSUES','FAILED','SKIPPED')) as finished_count
    from dispatch.stops s where s.trip_id = t.id) c
left join lateral (
    select s.address_text from dispatch.stops s
    where s.trip_id = t.id and s.status in ('PENDING','EN_ROUTE','ARRIVED','IN_SERVICE')
    order by s.seq limit 1) n on true
where t.company_id = :'company_id' and t.status <> 'CANCELLED'
  and ((t.planned_start_at < now() and coalesce(t.planned_end_at, t.planned_start_at) >= now() - interval '1 day')
       or (t.status = 'DRAFT' and t.planned_start_at is null))
order by t.planned_start_at nulls last, t.code;

\echo '== 5. Bản đồ đội xe (vị trí mới nhất)'
explain (analyze, buffers)
select vehicle_id, source, recorded_at, ST_Y(geo::geometry) as lat, ST_X(geo::geometry) as lon, speed_kmh, heading_deg
from tracking.vehicle_last_positions where company_id = :'company_id' order by vehicle_id;

\echo '== 6. Km thiết bị của một xe trong một chuyến (TrackingLocationStore)'
explain (analyze, buffers)
select case when count(*) < 2 then null
       else round((ST_Length(ST_MakeLine(geo::geometry order by recorded_at)::geography) / 1000)::numeric, 3) end as km
from tracking.location_points
where company_id = :'company_id' and vehicle_id = (select id from fleet.vehicles order by plate limit 1)
  and source = 'DEVICE' and recorded_at between now() - interval '3 days' and now() - interval '3 days' + interval '2 hours';

\echo '== 7. Danh sách kỳ bảng kê (StatementStore)'
explain (analyze, buffers)
select p.*, (select count(*) from settlement.statement_lines l where l.period_id = p.id) as line_count
from settlement.settlement_periods p where p.company_id = :'company_id'
order by p.period_start desc limit 50;

\echo '== 8. Báo cáo vận hành: chuyến theo ngày trong 31 ngày (reporting.v_trips)'
explain (analyze, buffers)
select v.business_date::text as key, count(*) as trips, sum(v.total_km) as km
from reporting.v_trips v
where v.company_id = :'company_id' and v.business_date between current_date - 31 and current_date
group by v.business_date;

\echo '== 9. Báo cáo vận hành: thời gian tại điểm (reporting.v_stop_times)'
explain (analyze, buffers)
select count(*) from reporting.v_stop_times v
where v.company_id = :'company_id' and v.business_date between current_date - 31 and current_date;

\echo '== 10. Báo cáo vận hành: đơn (reporting.v_orders)'
explain (analyze, buffers)
select count(*) from reporting.v_orders v
where v.company_id = :'company_id' and v.business_date between current_date - 31 and current_date;
