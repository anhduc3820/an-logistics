-- Hợp đồng khách hàng và quy tắc xếp kỳ bảng kê theo Đ-14 (MDM-05, BR-23).

create table masterdata.contracts (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  created_at timestamptz not null default now(), created_by uuid,
  updated_at timestamptz not null default now(), updated_by uuid,
  version bigint not null default 0,
  customer_id uuid not null references masterdata.customers (id),
  code text not null,
  valid_from date not null,
  valid_to date,
  period_type text not null default 'MONTH' check (period_type in ('WEEK', 'SEMI_MONTH', 'MONTH')),
  period_anchor_day smallint not null default 1,
  assignment_rule text not null default 'LAST_DELIVERY_DONE' check (assignment_rule in
    ('LAST_DELIVERY_DONE', 'FIRST_PICKUP_DONE', 'PAPERWORK_RECEIVED')),
  statement_template text not null default 'STANDARD',
  file_keys text[] not null default '{}',
  notes text,
  archived_at timestamptz,
  unique (company_id, code),
  check (valid_to is null or valid_from <= valid_to)
);
create index ix_contracts_customer on masterdata.contracts (company_id, customer_id);
