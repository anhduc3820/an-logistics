-- Xoá dữ liệu giả lập một năm (mã SIM-*) do seed-year.sql sinh ra. Chạy bằng tài khoản chủ bảng (tms_owner), chỉ ở
-- local/staging. Bảng append-only không bị đụng vì seed-year.sql không ghi vào đó (driver_events, audit_log, ...).
\set ON_ERROR_STOP on
begin;
delete from execution.billable_facts where trip_id in (select id from dispatch.trips where code like 'SIM-%');
delete from dispatch.stop_tasks where order_id in (select id from ordering.orders where code like 'SIM-ORD-%');
delete from dispatch.stops where trip_id in (select id from dispatch.trips where code like 'SIM-%');
delete from dispatch.trips where code like 'SIM-%';
delete from ordering.order_points where order_id in (select id from ordering.orders where code like 'SIM-ORD-%');
delete from ordering.orders where code like 'SIM-ORD-%';
-- vị trí giả lập: mọi điểm thiết bị không gắn chuyến trong khoảng thời gian đã sinh
delete from tracking.location_points where source = 'DEVICE' and trip_id is null and speed_kmh = 40;
commit;
