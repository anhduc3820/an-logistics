-- Thời điểm của StopTaskChanged đã áp dụng cho điểm, để bỏ qua sự kiện đến sai thứ tự (Đ-37).
alter table ordering.order_points add column stop_task_changed_at timestamptz;
