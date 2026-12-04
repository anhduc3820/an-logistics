-- Phiên đăng nhập Spring Session JDBC, giới hạn gọi Bucket4j và phiên theo thiết bị (ADR-07, Đ-09, Đ-13).

create table shared.spring_session (
  primary_id char(36) not null,
  session_id char(36) not null,
  creation_time bigint not null,
  last_access_time bigint not null,
  max_inactive_interval int not null,
  expiry_time bigint not null,
  principal_name varchar(100),
  constraint spring_session_pk primary key (primary_id)
);
create unique index spring_session_ix1 on shared.spring_session (session_id);
create index spring_session_ix2 on shared.spring_session (expiry_time);
create index spring_session_ix3 on shared.spring_session (principal_name);

create table shared.spring_session_attributes (
  session_primary_id char(36) not null,
  attribute_name varchar(200) not null,
  attribute_bytes bytea not null,
  constraint spring_session_attributes_pk primary key (session_primary_id, attribute_name),
  constraint spring_session_attributes_fk foreign key (session_primary_id)
    references shared.spring_session (primary_id) on delete cascade
);

-- Bộ đếm giới hạn gọi Bucket4j module PostgreSQL (Đ-13)
create table shared.rate_limit_buckets (
  id bigint primary key,
  state bytea
);

-- Phiên theo thiết bị để quản trị xem và thu hồi (tab 7, Đ-13). Bảng kỹ thuật, dọn sau 90 ngày.
create table identity.user_sessions (
  session_primary_id text primary key,
  company_id uuid not null,
  user_id uuid not null references identity.users (id),
  client text not null check (client in ('WEB', 'DRIVER_PWA')),
  device_id uuid,
  device_name text,
  ip inet,
  user_agent text,
  created_at timestamptz not null default now(),
  last_seen_at timestamptz not null default now(),
  revoked_at timestamptz,
  revoked_by uuid
);
create index ix_user_sessions_user on identity.user_sessions (company_id, user_id, created_at desc);

grant delete on shared.spring_session to tms_app;
grant delete on shared.spring_session_attributes to tms_app;
grant delete on shared.rate_limit_buckets to tms_app;
grant delete on identity.user_sessions to tms_app;
