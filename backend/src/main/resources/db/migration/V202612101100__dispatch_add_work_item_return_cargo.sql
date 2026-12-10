-- Hàng còn trên xe (Đ-17, Đ-41): dispatch không được gọi execution nên chép số liệu ngoại lệ vào việc cần xử lý.

alter table dispatch.work_items
  add column stop_task_id uuid,
  add column issue_type text check (issue_type in
    ('NOT_READY','SHORT','OVER','WRONG_GOODS','DAMAGED','PARTIAL_REJECT')),
  add column issue_items jsonb,
  add column return_order_id uuid;

create index ix_work_items_order on dispatch.work_items (company_id, order_id) where order_id is not null;
