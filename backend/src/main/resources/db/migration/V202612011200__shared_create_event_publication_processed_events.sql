-- Outbox của Spring Modulith (ADR-04), schema shared (tab 3 dòng 329). DDL v2 cho PostgreSQL chép từ
-- spring-modulith-events-jdbc-2.1.3.jar!/org/springframework/modulith/events/jdbc/schemas/v2/schema-postgresql.sql,
-- chỉ thêm tiền tố schema.
create table shared.event_publication (
  id                     uuid not null,
  listener_id            text not null,
  event_type             text not null,
  serialized_event       text not null,
  publication_date       timestamp with time zone not null,
  completion_date        timestamp with time zone,
  status                 text,
  completion_attempts    int,
  last_resubmission_date timestamp with time zone,
  primary key (id)
);
create index event_publication_serialized_event_hash_idx on shared.event_publication using hash (serialized_event);
create index event_publication_by_completion_date_idx on shared.event_publication (completion_date);

-- Nơi nhận idempotent theo eventId (tab 4 § Sự kiện nghiệp vụ; Đ-31). Bảng kỹ thuật, dọn sau 30 ngày như event_publication
create table shared.processed_events (
  listener     text not null,
  event_id     uuid not null,
  processed_at timestamptz not null default now(),
  primary key (listener, event_id)
);

-- bảng kỹ thuật: tms_app được xoá (tab 3 § Quyền cơ sở dữ liệu, Đ-09)
grant delete on shared.event_publication to tms_app;
grant delete on shared.processed_events to tms_app;
