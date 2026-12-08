-- Thông báo trong ứng dụng (PLT-03; DDL ở dinh-chinh-dac-ta.md Đ-13).
create table notification.notifications (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  user_id uuid not null,
  type text not null,
  priority text not null default 'NORMAL' check (priority in ('NORMAL','HIGH','CRITICAL')),
  -- không chứa dữ liệu cá nhân, như thông báo đẩy
  title text not null,
  ref_type text,
  ref_id uuid,
  created_at timestamptz not null default now(),
  read_at timestamptz
);

create index ix_notifications_unread on notification.notifications (user_id, created_at desc) where read_at is null;
create index ix_notifications_user on notification.notifications (user_id, created_at desc, id);
