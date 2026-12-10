-- Thiết bị giám sát hành trình (TRK-02; DDL Đ-05). active_trips và poll_state: Đ-42.

create table tracking.device_mappings (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  created_at timestamptz not null default now(),
  created_by uuid,
  updated_at timestamptz not null default now(),
  updated_by uuid,
  version bigint not null default 0,
  device_id text not null,
  vehicle_id uuid not null,
  plate_normalized text not null,
  active_from timestamptz not null,
  active_to timestamptz
);
create unique index uq_device_mappings_active on tracking.device_mappings (device_id) where active_to is null;
create unique index uq_device_mappings_active_vehicle on tracking.device_mappings (vehicle_id)
  where active_to is null;

create table tracking.trip_tracks (
  trip_id uuid primary key,
  company_id uuid not null,
  vehicle_id uuid,
  path geography(LineString, 4326) not null,
  point_count int not null,
  tolerance_m numeric(6, 1) not null,
  created_at timestamptz not null default now()
);

create table tracking.provider_raw_samples (
  id bigint generated always as identity primary key,
  received_at timestamptz not null default now(),
  payload jsonb not null
);
grant delete on tracking.provider_raw_samples to tms_app;

-- chuyến đang chạy, dựng từ sự kiện của dispatch; ended_at thay cho xoá dòng
create table tracking.active_trips (
  trip_id uuid primary key,
  company_id uuid not null,
  vehicle_id uuid,
  started_at timestamptz,
  ended_at timestamptz,
  stale_notified_at timestamptz
);
create index ix_active_trips_running on tracking.active_trips (company_id) where ended_at is null;

-- con trỏ và lần hỏi gần nhất của nguồn thiết bị, dùng chung cho mọi bản ứng dụng
create table tracking.poll_state (
  source text primary key,
  cursor_value text,
  polled_at timestamptz not null,
  poll_count bigint not null default 0
);

-- trip_tracks đã có bảng: chặn xoá phân vùng khi còn chuyến chưa lưu đường đi (Đ-09)
create or replace function tracking.drop_location_partition(month date)
returns int
language plpgsql
security definer
set search_path = pg_catalog, public, tracking
as $$
declare
  part_name text := 'location_points_y' || to_char(date_trunc('month', month), 'YYYY')
                    || 'm' || to_char(date_trunc('month', month), 'MM');
  missing boolean;
begin
  if to_regclass('tracking.' || part_name) is null then
    return 0;
  end if;
  execute format(
    'select exists (select 1 from tracking.%I p where p.trip_id is not null
       and not exists (select 1 from tracking.trip_tracks t where t.trip_id = p.trip_id))', part_name)
    into missing;
  if missing then
    raise exception 'còn chuyến chưa có trip_tracks: không được xoá phân vùng %', part_name
      using errcode = 'P0001';
  end if;
  execute format('drop table tracking.%I', part_name);
  return 1;
end;
$$;
