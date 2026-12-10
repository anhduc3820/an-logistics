-- Chứng từ gốc theo đơn (DOC-01, BR-20; DDL Đ-05).

create table documents.paperwork (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  created_at timestamptz not null default now(),
  created_by uuid,
  updated_at timestamptz not null default now(),
  updated_by uuid,
  version bigint not null default 0,
  order_id uuid not null unique,
  customer_id uuid not null,
  driver_id uuid,
  status text not null check (status in
    ('NOT_REQUIRED','NOT_COLLECTED','COLLECTED_BY_DRIVER','RECEIVED_BY_OFFICE','RETURNED_TO_CUSTOMER')),
  return_required boolean not null default false,
  collected_at timestamptz,
  collected_event_id uuid,
  received_at timestamptz,
  received_by uuid,
  returned_at timestamptz,
  returned_by uuid,
  note text
);

create index ix_paperwork_status on documents.paperwork (company_id, status, created_at);
create index ix_paperwork_driver on documents.paperwork (company_id, driver_id) where driver_id is not null;
create index ix_paperwork_customer on documents.paperwork (company_id, customer_id);
