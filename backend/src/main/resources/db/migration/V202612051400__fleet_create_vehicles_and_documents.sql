-- Hồ sơ tài xế, ngày nghỉ, xe, loại giấy tờ và giấy tờ xe/tài xế (MDM-02, MDM-03, Đ-05, Đ-14).

create table fleet.drivers (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  branch_id uuid,
  user_id uuid not null unique,
  employee_code text,
  status text not null default 'ACTIVE' check (status in ('ACTIVE', 'SUSPENDED')),
  status_note text,
  default_vehicle_id uuid,
  archived_at timestamptz,
  created_at timestamptz not null default now(),
  created_by uuid,
  updated_at timestamptz not null default now(),
  updated_by uuid,
  version bigint not null default 0
);

create table fleet.driver_leaves (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  driver_id uuid not null references fleet.drivers(id),
  from_date date not null,
  to_date date not null,
  note text,
  created_at timestamptz not null default now(),
  created_by uuid,
  updated_at timestamptz not null default now(),
  updated_by uuid,
  version bigint not null default 0,
  check (from_date <= to_date)
);

create index ix_driver_leaves_driver on fleet.driver_leaves (company_id, driver_id, from_date, to_date);

create table fleet.vehicles (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  branch_id uuid,
  plate text not null,
  plate_normalized text not null,
  kind text not null check (kind in ('TRUCK', 'TRACTOR', 'TRAILER')),
  vehicle_type_id uuid not null,
  ownership text not null default 'OWNED' check (ownership in ('OWNED', 'LEASED')),
  payload_kg numeric(12, 2),
  gross_weight_kg numeric(12, 2),
  default_driver_id uuid references fleet.drivers(id),
  availability text not null default 'AVAILABLE' check (availability in ('AVAILABLE', 'MAINTENANCE', 'SUSPENDED')),
  availability_note text,
  archived_at timestamptz,
  created_at timestamptz not null default now(),
  created_by uuid,
  updated_at timestamptz not null default now(),
  updated_by uuid,
  version bigint not null default 0,
  unique (company_id, plate_normalized)
);

create table fleet.compliance_document_types (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  code text not null,
  owner_type text not null check (owner_type in ('VEHICLE', 'DRIVER')),
  name text not null,
  has_expiry boolean not null default true,
  blocks_assignment boolean not null default true,
  applies_to_kinds text[] not null default '{}',
  archived_at timestamptz,
  created_at timestamptz not null default now(),
  created_by uuid,
  updated_at timestamptz not null default now(),
  updated_by uuid,
  version bigint not null default 0,
  unique (company_id, code)
);

create table fleet.compliance_documents (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  owner_type text not null check (owner_type in ('VEHICLE', 'DRIVER')),
  owner_id uuid not null,
  doc_type text not null,
  doc_no text,
  issued_on date,
  expires_on date,
  license_classes text[] not null default '{}',
  license_scheme text check (license_scheme in ('LEGACY_2017', 'LAW_2024')),
  photo_keys text[] not null default '{}',
  last_reminder_days smallint,
  archived_at timestamptz,
  created_at timestamptz not null default now(),
  created_by uuid,
  updated_at timestamptz not null default now(),
  updated_by uuid,
  version bigint not null default 0
);

create index ix_compliance_documents_expires on fleet.compliance_documents (expires_on);
create index ix_compliance_documents_owner on fleet.compliance_documents (company_id, owner_type, owner_id);
