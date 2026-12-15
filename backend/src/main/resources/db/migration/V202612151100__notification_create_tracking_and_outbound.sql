-- TRK-04, PLT-07: đường dẫn theo dõi đơn, bản chiếu đơn, tin gửi ra ngoài, bản sao cấu hình thông báo (Đ-47).

create table notification.customer_notification_settings (
  customer_id uuid primary key,
  company_id uuid not null,
  email_enabled boolean not null default false,
  emails text[] not null default '{}',
  events text[] not null default '{}'
    check (events <@ array['PICKED_UP','DELIVERED','DELIVERY_FAILED','STATEMENT_READY']::text[]),
  updated_at timestamptz not null default now()
);

create table notification.tracking_links (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  created_at timestamptz not null default now(),
  created_by uuid,
  updated_at timestamptz not null default now(),
  updated_by uuid,
  version bigint not null default 0,
  order_id uuid not null,
  code text not null unique,
  expires_at timestamptz,
  revoked_at timestamptz
);

-- một đơn một đường dẫn đang hiệu lực (tạo lười, idempotent theo đơn)
create unique index ux_tracking_links_order_active on notification.tracking_links (order_id) where revoked_at is null;
create index ix_tracking_links_expiry on notification.tracking_links (expires_at) where expires_at is not null;

create table notification.tracked_orders (
  order_id uuid primary key,
  company_id uuid not null,
  customer_id uuid not null,
  order_code text not null,
  order_type text not null,
  status text not null,
  points jsonb not null,
  trip_id uuid,
  vehicle_id uuid,
  next_stop_is_own boolean not null default false,
  finished_at timestamptz,
  plan_at timestamptz,
  updated_at timestamptz not null default now()
);

create index ix_tracked_orders_trip on notification.tracked_orders (trip_id) where trip_id is not null;
create index ix_tracked_orders_finished on notification.tracked_orders (finished_at) where finished_at is not null;

create table notification.outbound_messages (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  created_at timestamptz not null default now(),
  created_by uuid,
  updated_at timestamptz not null default now(),
  updated_by uuid,
  version bigint not null default 0,
  event_id uuid not null,
  order_id uuid,
  period_id uuid,
  channel text not null check (channel in ('EMAIL','ZALO_ZNS')),
  recipient text not null,
  status text not null check (status in ('PENDING','SENT','FAILED')),
  error_code text,
  sent_at timestamptz,
  unique (event_id, recipient, channel)
);

create index ix_outbound_messages_order on notification.outbound_messages (order_id, created_at desc) where order_id is not null;
create index ix_outbound_messages_created on notification.outbound_messages (created_at);

-- tab 3 § Quyền cơ sở dữ liệu: các bảng này được xoá khi dọn quá hạn
grant delete on notification.outbound_messages, notification.tracking_links, notification.tracked_orders to tms_app;
