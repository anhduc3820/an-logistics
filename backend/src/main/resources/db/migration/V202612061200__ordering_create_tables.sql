-- Bảng đơn hàng: ordering.orders, ordering.order_points, ordering.order_items (tab 3 § Đơn hàng, Đ-24, Đ-29).
-- Extension pg_trgm và postgis đã cài sẵn ở schema public.

create table ordering.orders (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  created_at timestamptz not null default now(),
  created_by uuid,
  updated_at timestamptz not null default now(),
  updated_by uuid,
  version bigint not null default 0,
  branch_id uuid,
  code text not null,
  type text not null check (type in ('DELIVERY','RETURN','TRANSFER')),
  customer_id uuid not null,
  contract_id uuid,
  customer_ref text,
  source_channel text not null check (source_channel in ('PHONE','ZALO','EMAIL','OTHER')),
  requested_by text,
  requested_at timestamptz,
  required_vehicle_type_id uuid,
  required_body_type text,
  cargo_description text,
  total_weight_kg numeric(12,2),
  total_volume_m3 numeric(12,3),
  total_packages int,
  total_pallets int,
  paperwork_required boolean not null default false,
  paperwork_return_required boolean not null default false,
  status text not null default 'UNASSIGNED' check (status in
    ('UNASSIGNED','RESCHEDULED','ASSIGNED','PICKING_UP','IN_TRANSIT','PARTIALLY_DONE',
     'FAILED','DONE_WITH_ISSUES','DONE','CANCELLED')),
  parent_order_id uuid references ordering.orders(id),
  return_of_order_id uuid references ordering.orders(id),
  cancelled_at timestamptz,
  cancel_reason_code text,
  late_cancel boolean not null default false,
  notes text,
  unique (company_id, code)
);

create index ix_orders_company_status_created on ordering.orders (company_id, status, created_at desc);
create index ix_orders_company_customer_created on ordering.orders (company_id, customer_id, created_at desc);
create index ix_orders_company_branch on ordering.orders (company_id, branch_id);
create index ix_orders_contract on ordering.orders (contract_id) where contract_id is not null;
create index ix_orders_vehicle_type on ordering.orders (required_vehicle_type_id)
  where required_vehicle_type_id is not null;
create index ix_orders_parent on ordering.orders (parent_order_id) where parent_order_id is not null;
create index ix_orders_return_of on ordering.orders (return_of_order_id) where return_of_order_id is not null;
create index ix_orders_code_trgm on ordering.orders using gin (code gin_trgm_ops);
create index ix_orders_customer_ref_trgm on ordering.orders using gin (customer_ref gin_trgm_ops) where customer_ref is not null;

create table ordering.order_points (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  created_at timestamptz not null default now(),
  created_by uuid,
  updated_at timestamptz not null default now(),
  updated_by uuid,
  version bigint not null default 0,
  order_id uuid not null references ordering.orders(id),
  seq smallint not null,
  type text not null check (type in ('PICKUP','DELIVERY')),
  attempt_no smallint not null default 1,
  previous_point_id uuid references ordering.order_points(id),
  party_id uuid,
  location_id uuid,
  address_text text,
  geo geography(Point,4326),
  contact_name text,
  contact_phone text,
  window_from timestamptz,
  window_to timestamptz,
  status text not null default 'UNPLANNED' check (status in
    ('UNPLANNED','PLANNED','IN_PROGRESS','DONE','DONE_WITH_ISSUES','FAILED','CANCELLED')),
  trip_id uuid,
  failure_party text check (failure_party in ('COMPANY','CUSTOMER','OTHER')),
  check (window_from is null or window_to is null or window_from < window_to),
  unique (order_id, seq, attempt_no)
);

create index ix_order_points_order on ordering.order_points (order_id, seq, attempt_no);
create index ix_order_points_trip on ordering.order_points (trip_id) where trip_id is not null;
create index ix_order_points_previous on ordering.order_points (previous_point_id) where previous_point_id is not null;
create index ix_order_points_party on ordering.order_points (party_id) where party_id is not null;
create index ix_order_points_location on ordering.order_points (location_id) where location_id is not null;

create table ordering.order_items (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  created_at timestamptz not null default now(),
  created_by uuid,
  updated_at timestamptz not null default now(),
  updated_by uuid,
  version bigint not null default 0,
  order_id uuid not null references ordering.orders(id),
  seq smallint not null,
  sku text,
  name text not null,
  unit text not null,
  quantity numeric(12,3) not null check (quantity > 0),
  weight_kg numeric(12,2),
  volume_m3 numeric(12,3),
  -- dòng bị gỡ khi sửa đơn không bị xoá (Đ-35)
  archived_at timestamptz
);

create index ix_order_items_order on ordering.order_items (order_id, seq);
