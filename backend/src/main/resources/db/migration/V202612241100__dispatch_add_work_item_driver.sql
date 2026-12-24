-- Tài xế gây ra việc cần xử lý (Đ-66): SOS ngoài ca không có chuyến để lần ra người bấm. Chỉ giữ mã tài khoản; tên và
-- số điện thoại đọc lúc hiện danh sách. Trống ở việc cũ và khi không rõ ai bấm.

alter table dispatch.work_items add column driver_user_id uuid;
