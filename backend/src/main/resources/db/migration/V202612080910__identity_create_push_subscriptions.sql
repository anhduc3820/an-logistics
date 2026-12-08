-- Đăng ký Web Push (PLT-03; DDL ở dinh-chinh-dac-ta.md Đ-05). Bảng kỹ thuật, được xoá khi nhà cung cấp trả 404/410.
create table identity.push_subscriptions (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  user_id uuid not null references identity.users(id),
  device_id uuid not null,
  endpoint text not null unique,
  p256dh text not null,
  auth text not null,
  created_at timestamptz not null default now(),
  last_success_at timestamptz
);

create index ix_push_subscriptions_user on identity.push_subscriptions (company_id, user_id, device_id);

grant delete on identity.push_subscriptions to tms_app;
