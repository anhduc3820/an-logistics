-- Nhà xe thuê ngoài, xe và tài xế thường dùng theo Đ-14 (MDM-07).

create table masterdata.carriers (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  created_at timestamptz not null default now(), created_by uuid,
  updated_at timestamptz not null default now(), updated_by uuid,
  version bigint not null default 0,
  code text not null,
  name text not null,
  tax_code text,
  contact_name text,
  contact_phone text,
  archived_at timestamptz,
  unique (company_id, code)
);

create table masterdata.carrier_vehicles (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  created_at timestamptz not null default now(), created_by uuid,
  updated_at timestamptz not null default now(), updated_by uuid,
  version bigint not null default 0,
  carrier_id uuid not null references masterdata.carriers (id),
  plate text not null,
  plate_normalized text not null,
  vehicle_type_id uuid references masterdata.vehicle_types (id),
  archived_at timestamptz
);
create index ix_carrier_vehicles_carrier on masterdata.carrier_vehicles (company_id, carrier_id);

create table masterdata.carrier_drivers (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  created_at timestamptz not null default now(), created_by uuid,
  updated_at timestamptz not null default now(), updated_by uuid,
  version bigint not null default 0,
  carrier_id uuid not null references masterdata.carriers (id),
  full_name text not null,
  phone text,
  archived_at timestamptz
);
create index ix_carrier_drivers_carrier on masterdata.carrier_drivers (company_id, carrier_id);
