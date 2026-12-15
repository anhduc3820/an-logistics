-- ORD-06: mẫu đơn định kỳ và nhật ký lần sinh đơn (Đ-49, BR-31, BR-32).

create table ordering.recurring_orders (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  created_at timestamptz not null default now(),
  created_by uuid,
  updated_at timestamptz not null default now(),
  updated_by uuid,
  version bigint not null default 0,
  name text not null,
  customer_id uuid not null,
  contract_id uuid,
  template jsonb not null,
  weekdays smallint[] not null check (cardinality(weekdays) > 0 and weekdays <@ array[1,2,3,4,5,6,7]::smallint[]),
  valid_from date not null,
  valid_to date,
  skip_dates date[] not null default '{}',
  paused_at timestamptz,
  archived_at timestamptz,
  check (valid_to is null or valid_to >= valid_from)
);

create index ix_recurring_orders_company_active
  on ordering.recurring_orders (company_id, valid_from) where archived_at is null;
create index ix_recurring_orders_customer on ordering.recurring_orders (customer_id);

create table ordering.recurring_order_runs (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  created_at timestamptz not null default now(),
  created_by uuid,
  updated_at timestamptz not null default now(),
  updated_by uuid,
  version bigint not null default 0,
  recurring_order_id uuid not null references ordering.recurring_orders(id),
  pickup_date date not null,
  order_id uuid references ordering.orders(id),
  error_code text,
  unique (recurring_order_id, pickup_date)
);

create index ix_recurring_order_runs_order on ordering.recurring_order_runs (order_id) where order_id is not null;
