-- Đ-48: hạn nộp chứng từ gốc đọc từ khoá paperwork.on_time_days thay cho 7 ngày cứng.
create or replace view reporting.v_orders as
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
