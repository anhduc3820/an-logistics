-- Sự kiện tài xế mà điện thoại không gửi vào được theo đường events:batch, bàn giao cho văn phòng xử lý (Đ-62).
-- Không có cột toạ độ (BR-28). Giữ lâu như driver_events: không có việc dọn, tms_app không có quyền DELETE.
create table execution.undelivered_events (
  id uuid primary key,
  company_id uuid not null,
  created_at timestamptz not null default now(),
  created_by uuid,
  updated_at timestamptz not null default now(),
  updated_by uuid,
  version bigint not null default 0,
  driver_user_id uuid,
  reported_by uuid not null,
  device_id uuid not null,
  type text,
  trip_id uuid,
  stop_id uuid,
  stop_task_id uuid,
  payload jsonb not null default '{}',
  device_time timestamptz,
  app_version text,
  reason_code text not null,
  received_at timestamptz not null,
  resolution text not null default 'OPEN' check (resolution in ('OPEN', 'ENTERED', 'DISMISSED')),
  resolved_by uuid,
  resolved_at timestamptz,
  resolution_note text
);

create index ix_undelivered_events_resolution
  on execution.undelivered_events (company_id, resolution, received_at);
