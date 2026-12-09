-- Thứ tự thực tế của điểm dừng khi tài xế đổi thứ tự trên đường (STOPS_REORDERED, BR-11, Đ-39);
-- giữ nguyên cột seq là thứ tự kế hoạch.

alter table dispatch.stops
  add column actual_seq smallint;
