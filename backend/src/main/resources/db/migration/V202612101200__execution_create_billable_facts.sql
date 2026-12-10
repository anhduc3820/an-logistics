-- Dữ kiện phát sinh (tab 2, DDL Đ-05, Đ-41). Tính lại khi sửa số liệu thì tăng revision (kỳ chưa chốt).

create table execution.billable_facts (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  created_at timestamptz not null default now(),
  created_by uuid,
  updated_at timestamptz not null default now(),
  updated_by uuid,
  version bigint not null default 0,
  trip_id uuid not null,
  order_id uuid,
  stop_id uuid,
  fact_type text not null check (fact_type in
    ('TOTAL_KM','LOADED_KM','EMPTY_KM','STOP_COUNT','WAIT_MIN','HANDLING_MIN','HANDLED_BY',
     'OVERNIGHT_COUNT','REDELIVERY_COUNT','LATE_CANCEL','RETURN','WEIGHT_KG','VOLUME_M3',
     'PACKAGES','PALLETS','VEHICLE_TYPE_USED')),
  value_numeric numeric(14,3),
  value_text text,
  flags text[] not null default '{}',
  revision int not null default 1,
  source_event_id uuid,
  unique nulls not distinct (trip_id, order_id, stop_id, fact_type)
);

create index ix_billable_facts_trip on execution.billable_facts (company_id, trip_id);
