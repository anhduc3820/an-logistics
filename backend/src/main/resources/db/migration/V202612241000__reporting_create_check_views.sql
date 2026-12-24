-- Kiểm tra nhất quán giữa các phân hệ (ENG-111, tab 3 § View kiểm tra nhất quán). Mỗi view một quy tắc, một dòng một vi
-- phạm: item_id là bản ghi sai, related_id là bản ghi liên quan, changed_at là lần đổi cuối của các bản ghi liên quan.
-- Không lọc tuổi ở đây: việc nền bỏ qua dòng mới đổi (sự kiện còn đang tới), bước kiểm tra trong CI thì không.
-- Không có dữ liệu cá nhân.

-- Việc còn chờ trên chuyến đã kết thúc
create view reporting.v_check_pending_tasks as
select t.company_id,
       st.id as item_id,
       t.id as related_id,
       greatest(st.updated_at, t.updated_at) as changed_at
from dispatch.stop_tasks st
join dispatch.stops s on s.id = st.stop_id
join dispatch.trips t on t.id = s.trip_id
where st.status = 'PENDING' and t.status in ('COMPLETED', 'CANCELLED');

-- Đơn đã huỷ mà xe vẫn được giao việc. Huỷ muộn giữ lại việc đã làm xong nên chỉ xét PENDING (BR-04).
create view reporting.v_check_cancelled_orders as
select o.company_id,
       o.id as item_id,
       s.trip_id as related_id,
       greatest(o.updated_at, max(st.updated_at)) as changed_at
from ordering.orders o
join dispatch.stop_tasks st on st.order_id = o.id and st.status = 'PENDING'
join dispatch.stops s on s.id = st.stop_id
where o.status = 'CANCELLED'
group by o.company_id, o.id, s.trip_id, o.updated_at;

-- Đơn chưa kết thúc mà không ai thấy: không ở chuyến nào còn mở, không trong danh sách chờ, không có việc cần xử lý.
-- Điều kiện "đang chờ" phải giống OrderStore.findWaiting; ConsistencyViewsIT so hai bên.
create view reporting.v_check_lost_orders as
select o.company_id,
       o.id as item_id,
       null::uuid as related_id,
       greatest(o.updated_at,
                (select max(st.updated_at) from dispatch.stop_tasks st where st.order_id = o.id)) as changed_at
from ordering.orders o
where o.status not in ('DONE', 'DONE_WITH_ISSUES', 'FAILED', 'CANCELLED')
  and not exists (select 1 from ordering.orders c where c.parent_order_id = o.id)
  and not exists (select 1
                  from dispatch.stop_tasks st
                  join dispatch.stops s on s.id = st.stop_id
                  join dispatch.trips t on t.id = s.trip_id
                  where st.order_id = o.id and st.status = 'PENDING'
                    and t.status not in ('COMPLETED', 'CANCELLED', 'TRANSFERRED'))
  and not exists (select 1 from dispatch.work_items w where w.order_id = o.id and w.status <> 'CLOSED')
  and not (o.status in ('UNASSIGNED', 'RESCHEDULED')
           or (o.status in ('PICKING_UP', 'IN_TRANSIT', 'PARTIALLY_DONE')
               and exists (select 1 from ordering.order_points w
                           where w.order_id = o.id and w.status = 'UNPLANNED')
               and (exists (select 1 from ordering.order_points g
                            where g.order_id = o.id and g.type = 'PICKUP'
                              and g.status in ('DONE', 'DONE_WITH_ISSUES'))
                    or not exists (select 1 from ordering.order_points f
                                   where f.order_id = o.id and f.type = 'PICKUP' and f.status = 'FAILED'
                                     and not exists (select 1 from ordering.order_points n
                                                     where n.previous_point_id = f.id and n.status <> 'CANCELLED')))));

-- Km của chuyến đã hoàn thành lệch giữa dispatch, execution và bản sao của settlement. Thiếu km đồng hồ thì chỉ so hai
-- nơi sau. Bỏ chuyến có đơn trong kỳ đã chốt: bảng kê khi đó không được đổi theo (BR-24).
create view reporting.v_check_trip_km as
select t.company_id,
       t.id as item_id,
       null::uuid as related_id,
       greatest(t.updated_at, f.updated_at, ts.updated_at) as changed_at
from dispatch.trips t
left join execution.billable_facts f
  on f.trip_id = t.id and f.order_id is null and f.stop_id is null and f.fact_type = 'TOTAL_KM'
left join settlement.trip_snapshots ts on ts.trip_id = t.id
left join lateral (
    select round((x ->> 'valueNumeric')::numeric, 3) as km
    from jsonb_array_elements(ts.facts_data) x
    where x ->> 'factType' = 'TOTAL_KM' and x ->> 'orderId' is null and x ->> 'stopId' is null
    limit 1) sf on true
where t.status = 'COMPLETED'
  and (f.value_numeric is distinct from sf.km
       or (t.odometer_start_km is not null and t.odometer_end_km is not null
           and t.odometer_end_km - t.odometer_start_km is distinct from f.value_numeric))
  and not exists (select 1
                  from settlement.order_snapshots os
                  join settlement.statement_lines l on l.order_id = os.order_id and l.company_id = os.company_id
                  join settlement.settlement_periods p on p.id = l.period_id
                  where os.trip_ids @> array[t.id] and p.status <> 'OPEN');

-- Hai chuyến chưa kết thúc dùng chung xe, rơ-moóc hoặc tài xế cùng giờ mà không ai xác nhận SCHEDULE_OVERLAP (BR-09).
-- Cùng điều kiện với TripStore.busyResources; lần xác nhận đọc như TripStore.acknowledgedWarnings (Đ-64).
create view reporting.v_check_shared_resources as
with used as (
    select t.id, t.company_id, t.planned_start_at, t.planned_end_at, t.updated_at, r.resource_id,
           exists (select 1
                   from dispatch.trip_assignments a
                   where a.trip_id = t.id and a.action in ('ASSIGNED', 'DISPATCHED')
                     and 'SCHEDULE_OVERLAP' = any(a.acknowledged_warnings)
                     and (a.occurred_at, a.created_at, a.id) >= (
                         select l.occurred_at, l.created_at, l.id
                         from dispatch.trip_assignments l
                         where l.trip_id = t.id and l.action = 'ASSIGNED'
                         order by l.occurred_at desc, l.created_at desc, l.id desc limit 1)) as acknowledged
    from dispatch.trips t
    cross join lateral (values (t.vehicle_id), (t.trailer_id), (t.driver_id)) r(resource_id)
    where t.status not in ('COMPLETED', 'CANCELLED') and r.resource_id is not null
)
select distinct a.company_id,
                a.id as item_id,
                b.id as related_id,
                greatest(a.updated_at, b.updated_at) as changed_at
from used a
join used b on b.company_id = a.company_id and b.resource_id = a.resource_id and b.id > a.id
  and b.planned_start_at < a.planned_end_at and b.planned_end_at > a.planned_start_at
where not a.acknowledged and not b.acknowledged;
