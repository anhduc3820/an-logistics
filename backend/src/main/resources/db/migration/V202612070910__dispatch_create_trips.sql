-- Lõi điều phối: trips, stops, stop_tasks, trip_assignments (tab 3 § Điều phối, Đ-04, Đ-05, Đ-24, Đ-27, Đ-37).
-- tms_app không có DELETE: việc bỏ khỏi chuyến chuyển CANCELLED, không xoá.

create table dispatch.trips (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  created_at timestamptz not null default now(),
  created_by uuid,
  updated_at timestamptz not null default now(),
  updated_by uuid,
  version bigint not null default 0,
  branch_id uuid,
  code text not null,
  kind text not null check (kind in ('OWN','OUTSOURCED')),
  status text not null default 'DRAFT' check (status in
    ('DRAFT','DISPATCHED','ACCEPTED','IN_PROGRESS','TRANSFERRED','COMPLETED','CANCELLED')),
  vehicle_id uuid,
  trailer_id uuid,
  driver_id uuid,
  driver_user_id uuid,
  carrier_id uuid,
  carrier_plate text,
  carrier_driver_name text,
  carrier_driver_phone text,
  planned_start_at timestamptz,
  planned_end_at timestamptz,
  dispatched_at timestamptz,
  first_seen_at timestamptz,
  accepted_at timestamptz,
  started_at timestamptz,
  completed_at timestamptz,
  cancelled_at timestamptz,
  late_cancel boolean not null default false,
  odometer_start_km numeric(10,1),
  odometer_end_km numeric(10,1),
  transferred_from_trip_id uuid references dispatch.trips(id),
  notes text,
  -- số phiên bản giấy vận tải, tăng khi xe, tài xế hoặc điểm đổi (Đ-18, Đ-37)
  waybill_version int not null default 1,
  unique (company_id, code),
  check ((kind = 'OWN' and carrier_id is null) or (kind = 'OUTSOURCED' and driver_id is null))
);

create index ix_trips_company_status_start on dispatch.trips (company_id, status, planned_start_at);
create index ix_trips_driver_status on dispatch.trips (driver_id, status);
create index ix_trips_vehicle_start on dispatch.trips (vehicle_id, planned_start_at);
create index ix_trips_driver_user_updated on dispatch.trips (company_id, driver_user_id, updated_at, id);
create index ix_trips_trailer on dispatch.trips (trailer_id) where trailer_id is not null;
create index ix_trips_carrier on dispatch.trips (carrier_id) where carrier_id is not null;
create index ix_trips_branch on dispatch.trips (company_id, branch_id);
create index ix_trips_transferred_from on dispatch.trips (transferred_from_trip_id)
  where transferred_from_trip_id is not null;

create table dispatch.stops (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  created_at timestamptz not null default now(),
  created_by uuid,
  updated_at timestamptz not null default now(),
  updated_by uuid,
  version bigint not null default 0,
  trip_id uuid not null references dispatch.trips(id),
  seq smallint not null,
  location_id uuid,
  address_text text,
  geo geography(Point,4326),
  geofence_radius_m int,
  status text not null default 'PENDING' check (status in
    ('PENDING','EN_ROUTE','ARRIVED','IN_SERVICE','DONE','DONE_WITH_ISSUES',
     'FAILED','SKIPPED','CANCELLED','TRANSFERRED')),
  arrived_at timestamptz,
  work_started_at timestamptz,
  done_at timestamptz,
  departed_at timestamptz,
  handled_by text check (handled_by in ('DRIVER','WAREHOUSE','HIRED')),
  geofence_mismatch boolean not null default false,
  backfilled boolean not null default false,
  skip_reason_code text
);

create index ix_stops_trip on dispatch.stops (trip_id, seq);
create index ix_stops_location on dispatch.stops (location_id) where location_id is not null;

create table dispatch.stop_tasks (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  created_at timestamptz not null default now(),
  created_by uuid,
  updated_at timestamptz not null default now(),
  updated_by uuid,
  version bigint not null default 0,
  stop_id uuid not null references dispatch.stops(id),
  order_id uuid not null,
  order_point_id uuid not null,
  status text not null default 'PENDING' check (status in
    ('PENDING','DONE','DONE_WITH_ISSUES','FAILED','CANCELLED','TRANSFERRED')),
  completed_at timestamptz,
  recipient_name text,
  backfilled boolean not null default false,
  -- yêu cầu bằng chứng chép từ khách lúc gửi chuyến (Đ-24)
  required_photos smallint not null default 0,
  signature_required boolean not null default false,
  document_photo_required boolean not null default false,
  recipient_name_required boolean not null default false,
  paperwork_collect_required boolean not null default false,
  origin_event_id uuid
);

-- mỗi điểm của đơn chỉ có một việc đang hiệu lực
create unique index uq_stop_tasks_active on dispatch.stop_tasks (order_point_id)
  where status not in ('CANCELLED','TRANSFERRED');
create index ix_stop_tasks_stop on dispatch.stop_tasks (stop_id);
create index ix_stop_tasks_order on dispatch.stop_tasks (order_id);

-- lịch sử gán, đổi, nhận, từ chối; chỉ ghi thêm (Đ-05)
create table dispatch.trip_assignments (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  trip_id uuid not null references dispatch.trips(id),
  action text not null check (action in
    ('ASSIGNED','UNASSIGNED','DISPATCHED','RECALLED','ACCEPTED','REJECTED','TRANSFERRED')),
  vehicle_id uuid,
  trailer_id uuid,
  driver_id uuid,
  carrier_id uuid,
  acknowledged_warnings text[] not null default '{}',
  reason_code text,
  note text,
  occurred_at timestamptz not null,
  actor_user_id uuid,
  created_at timestamptz not null default now()
);

create index ix_trip_assignments_trip on dispatch.trip_assignments (trip_id, occurred_at);
create index ix_trip_assignments_driver on dispatch.trip_assignments (driver_id) where driver_id is not null;
create index ix_trip_assignments_vehicle on dispatch.trip_assignments (vehicle_id) where vehicle_id is not null;

revoke update on dispatch.trip_assignments from tms_app;
