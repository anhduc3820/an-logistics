-- Dữ liệu khởi tạo các khoá cài đặt và 11 nhóm lý do theo Đ-12 (chỉ thêm khi chưa có, không ghi đè sửa đổi của quản trị).
-- Tiền tố R__zz_ để chạy sau R__shared_seed_company.sql (Đ-32).

with company as (
  select id from shared.companies where code = 'ANL'
),
default_settings(key, value) as (
  values
    ('geofence.default_radius_m', '200'::jsonb),
    ('odometer.deviation_pct', '15'::jsonb),
    ('sync.clock_skew_min', '10'::jsonb),
    ('sync.pending_warn_min', '30'::jsonb),
    ('driver.history_days', '7'::jsonb),
    ('driver.min_app_version', '"1.0.0"'::jsonb),
    ('fleet.reminder_days', '[30, 15, 7]'::jsonb),
    ('edit.approval_threshold_pct', '10'::jsonb),
    ('shift.auto_close_idle_h', '2'::jsonb),
    ('dispatch.unseen_alert_min', '15'::jsonb),
    ('dispatch.not_accepted_alert_min', '60'::jsonb),
    ('dispatch.not_started_alert_min', '15'::jsonb),
    ('dispatch.late_alert_min', '30'::jsonb),
    ('kpi.on_time_tolerance_min', '15'::jsonb),
    ('kpi.target_evidence_pct', '98'::jsonb),
    ('kpi.target_km_valid_pct', '95'::jsonb),
    ('kpi.target_backfill_max_pct', '5'::jsonb),
    ('kpi.target_device_position_pct', '90'::jsonb),
    ('tracking.poll_interval_s', '30'::jsonb),
    ('tracking.stale_alert_min', '10'::jsonb),
    ('statement.photo_link_days', '90'::jsonb),
    ('settlement.default_period_type', '"MONTH"'::jsonb),
    ('settlement.default_assignment_rule', '"LAST_DELIVERY_DONE"'::jsonb),
    ('retention.photo_months', '24'::jsonb),
    ('retention.location_months', '12'::jsonb),
    ('dispatch.return_auto_attach', 'false'::jsonb),
    ('sos.oncall_user_ids', '[]'::jsonb),
    ('sos.hotline', '""'::jsonb),
    ('sos.escalate_after_min', '5'::jsonb),
    ('paperwork.on_time_days', '1'::jsonb),
    ('dispatch.max_customers_per_trip', '2'::jsonb),
    ('business_day.cutoff_time', '"04:00"'::jsonb),
    ('order.recurring_lead_days', '1'::jsonb),
    ('tracking_link.expire_days', '7'::jsonb),
    ('shift.types', '[{"code":"DAY","start":"08:00","end":"20:00","breakMinutes":60},{"code":"NIGHT","start":"17:00","end":"02:00","breakMinutes":60}]'::jsonb)
)
insert into settings.settings (company_id, key, value)
select company.id, s.key, s.value
from company
cross join default_settings s
on conflict (company_id, key) do nothing;

with company as (
  select id from shared.companies where code = 'ANL'
),
default_reasons(group_code, code, label, requires_photo, requires_note, sort_order) as (
  values
    ('ORDER_EDIT', 'CUSTOMER_REQUEST', 'Khách hàng yêu cầu', false, false, 1),
    ('ORDER_EDIT', 'DATA_ENTRY_ERROR', 'Sai sót nhập liệu', false, false, 2),
    ('ORDER_EDIT', 'OTHER', 'Lý do khác', false, true, 99),

    ('CANCEL', 'CUSTOMER_CANCELLED', 'Khách hàng huỷ đơn', false, false, 1),
    ('CANCEL', 'GOODS_NOT_READY', 'Hàng chưa sẵn sàng', false, false, 2),
    ('CANCEL', 'NO_VEHICLE', 'Không có xe đáp ứng', false, false, 3),
    ('CANCEL', 'DUPLICATE_ORDER', 'Trùng đơn hàng', false, false, 4),
    ('CANCEL', 'OTHER', 'Lý do khác', false, true, 99),

    ('RESCHEDULE', 'RECEIVER_CLOSED', 'Bên nhận đóng cửa', false, false, 1),
    ('RESCHEDULE', 'RECEIVER_REQUESTED', 'Bên nhận yêu cầu hẹn lại', false, false, 2),
    ('RESCHEDULE', 'CUSTOMER_REQUESTED', 'Khách hàng yêu cầu hẹn lại', false, false, 3),
    ('RESCHEDULE', 'OTHER', 'Lý do khác', false, true, 99),

    ('FAILED', 'RECEIVER_ABSENT', 'Không có người nhận', true, false, 1),
    ('FAILED', 'RECEIVER_REFUSED', 'Bên nhận từ chối nhận hàng', true, true, 2),
    ('FAILED', 'WRONG_ADDRESS', 'Sai địa chỉ giao hàng', false, true, 3),
    ('FAILED', 'NO_ACCESS', 'Xe không vào được điểm giao', true, false, 4),
    ('FAILED', 'OTHER', 'Lý do khác', false, true, 99),

    ('REJECT', 'NOT_AVAILABLE', 'Tài xế không sẵn sàng', false, false, 1),
    ('REJECT', 'VEHICLE_PROBLEM', 'Xe gặp sự cố', false, true, 2),
    ('REJECT', 'HEALTH', 'Lý do sức khoẻ', false, false, 3),
    ('REJECT', 'OTHER', 'Lý do khác', false, true, 99),

    ('ISSUE', 'PACKAGING_DAMAGED', 'Bao bì hư hỏng', true, false, 1),
    ('ISSUE', 'COUNT_MISMATCH', 'Chênh lệch số lượng', true, true, 2),
    ('ISSUE', 'DOCUMENT_MISMATCH', 'Sai lệch chứng từ', true, true, 3),
    ('ISSUE', 'OTHER', 'Lý do khác', false, true, 99),

    ('SKIP', 'GATE_CLOSED', 'Cổng đóng', true, false, 1),
    ('SKIP', 'QUEUE_TOO_LONG', 'Xếp hàng chờ quá lâu', false, true, 2),
    ('SKIP', 'ROUTE_CHANGE', 'Thay đổi tuyến đường', false, true, 3),
    ('SKIP', 'OTHER', 'Lý do khác', false, true, 99),

    ('INCIDENT', 'BREAKDOWN', 'Xe hỏng', true, true, 1),
    ('INCIDENT', 'ACCIDENT', 'Tai nạn giao thông', true, true, 2),
    ('INCIDENT', 'TRAFFIC_STOP', 'CSGT / cơ quan chức năng kiểm tra', false, true, 3),
    ('INCIDENT', 'CUSTOMER_REFUSED', 'Khách từ chối xử lý tại điểm', false, true, 4),
    ('INCIDENT', 'OTHER', 'Sự cố khác', false, true, 99),

    ('BACKFILL', 'NO_PHONE', 'Tài xế không có điện thoại', false, true, 1),
    ('BACKFILL', 'APP_ERROR', 'Lỗi ứng dụng tài xế', false, true, 2),
    ('BACKFILL', 'NO_SIGNAL_LONG', 'Mất sóng kéo dài', false, true, 3),
    ('BACKFILL', 'OUTSOURCED', 'Chuyến xe thuê ngoài', false, false, 4),
    ('BACKFILL', 'OTHER', 'Lý do khác', false, true, 99),

    ('EDIT', 'ODOMETER_MISREAD', 'Nhập nhầm số km đồng hồ', false, true, 1),
    ('EDIT', 'TIME_MISSED', 'Quên bấm mốc giờ tại điểm', false, true, 2),
    ('EDIT', 'CUSTOMER_DISPUTE', 'Điều chỉnh theo đối soát khách hàng', false, true, 3),
    ('EDIT', 'OTHER', 'Lý do khác', false, true, 99),

    ('REOPEN', 'CUSTOMER_DISPUTE', 'Khách hàng khiếu nại bảng kê', false, true, 1),
    ('REOPEN', 'MISSING_ORDER', 'Thiếu đơn hàng trong kỳ', false, true, 2),
    ('REOPEN', 'DATA_ERROR', 'Sai sót số liệu đối soát', false, true, 3),
    ('REOPEN', 'OTHER', 'Lý do khác', false, true, 99)
)
insert into settings.reason_codes (company_id, group_code, code, label, requires_photo, requires_note, sort_order)
select company.id, r.group_code, r.code, r.label, r.requires_photo, r.requires_note, r.sort_order
from company
cross join default_reasons r
on conflict (company_id, group_code, code) do nothing;
