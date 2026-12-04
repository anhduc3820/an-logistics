-- Danh mục loại xe theo Đ-14 (MDM-01).

create table masterdata.vehicle_types (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  created_at timestamptz not null default now(), created_by uuid,
  updated_at timestamptz not null default now(), updated_by uuid,
  version bigint not null default 0,
  code text not null,
  name text not null,
  kind text not null check (kind in ('TRUCK', 'TRACTOR', 'TRAILER')),
  payload_kg numeric(12, 2),
  gross_weight_kg numeric(12, 2),
  volume_m3 numeric(12, 3),
  pallet_capacity smallint,
  inner_length_m numeric(5, 2),
  inner_width_m numeric(5, 2),
  inner_height_m numeric(5, 2),
  body_type text check (body_type in
    ('CLOSED', 'CANVAS', 'OPEN', 'REFRIGERATED', 'FLATBED', 'CONTAINER_CHASSIS', 'OTHER')),
  equipment text[] not null default '{}',
  archived_at timestamptz,
  unique (company_id, code)
);
create index ix_vehicle_types_company on masterdata.vehicle_types (company_id, code);
