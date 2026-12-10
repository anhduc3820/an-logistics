-- Lần sửa số liệu sau khi chuyến hoàn thành (BR-22, Đ-05, Đ-15) và cột khoá kỳ đã chốt trên đơn, chuyến (BR-24, Đ-43).

alter table ordering.orders
  add column locked_period_ids uuid[] not null default '{}';

alter table dispatch.trips
  add column locked_period_ids uuid[] not null default '{}';

create table dispatch.corrections (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  created_at timestamptz not null default now(),
  created_by uuid,
  updated_at timestamptz not null default now(),
  updated_by uuid,
  version bigint not null default 0,
  trip_id uuid not null references dispatch.trips(id),
  stop_id uuid references dispatch.stops(id),
  field text not null check (field in
    ('ODOMETER_START','ODOMETER_END','ARRIVED_AT','WORK_STARTED_AT','DONE_AT','DEPARTED_AT','HANDLED_BY')),
  old_value text,
  new_value text not null,
  deviation_pct numeric(6,2),
  reason_code text not null,
  reason_text text,
  status text not null check (status in ('APPLIED','PENDING_APPROVAL','REJECTED')),
  decided_by uuid,
  decided_at timestamptz,
  decision_note text,
  check (decided_by is null or decided_by <> created_by)
);

create index ix_corrections_trip on dispatch.corrections (company_id, trip_id, created_at desc);
create index ix_corrections_status on dispatch.corrections (company_id, status, created_at desc);
