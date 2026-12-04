-- Bảng quy tắc hạng GPLX toàn hệ thống (Đ-14, BR-08). Dữ liệu do R__fleet_license_class_rules.sql ghi đè.

create table fleet.license_class_rules (
  id uuid primary key default uuidv7(),
  license_class text not null,
  scheme text not null check (scheme in ('LEGACY_2017', 'LAW_2024')),
  vehicle_kind text not null check (vehicle_kind in ('TRUCK', 'TRACTOR')),
  weight_basis text not null check (weight_basis in ('GROSS', 'PAYLOAD')),
  min_weight_kg numeric(12, 2),
  max_weight_kg numeric(12, 2),
  max_trailer_gross_kg numeric(12, 2),
  allows_semi_trailer boolean not null default false,
  legal_ref text not null,
  effective_from date not null,
  effective_to date,
  unique (license_class, scheme, vehicle_kind, effective_from)
);
