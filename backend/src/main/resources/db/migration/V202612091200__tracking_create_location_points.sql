-- Phân hệ tracking: vị trí (phân vùng tháng), vị trí mới nhất của xe, bảng tra cứu đồng ý (tab 3 § Vị trí, Đ-09,
-- Đ-24, Đ-40). Mọi vị trí PHONE mang vehicle_id/trip_id của chuyến đang chạy lúc nhận; driver_id của điểm PHONE
-- giữ user id của tài xế (sự kiện không mang mã hồ sơ tài xế).

create table tracking.location_points (
  id bigint generated always as identity,
  company_id uuid not null,
  vehicle_id uuid, driver_id uuid, trip_id uuid,
  source text not null check (source in ('DEVICE', 'PHONE')),
  recorded_at timestamptz not null,
  received_at timestamptz not null default now(),
  geo geography(Point, 4326) not null,
  speed_kmh real, heading_deg smallint, accuracy_m real, device_odometer_km numeric(10, 1),
  primary key (id, recorded_at)
) partition by range (recorded_at);

create unique index uq_lp_device on tracking.location_points (vehicle_id, recorded_at)
  where source = 'DEVICE';
create index ix_lp_vehicle_time on tracking.location_points (vehicle_id, recorded_at desc);
create index ix_lp_time_brin on tracking.location_points using brin (recorded_at);

create table tracking.vehicle_last_positions (
  vehicle_id uuid primary key, company_id uuid not null,
  source text not null check (source in ('DEVICE', 'PHONE')),
  recorded_at timestamptz not null,
  geo geography(Point, 4326) not null, speed_kmh real, heading_deg smallint
);
create index ix_vlp_company on tracking.vehicle_last_positions (company_id);

create table tracking.consent_lookup (
  company_id uuid not null,
  user_id uuid not null,
  policy_version text not null,
  granted_at timestamptz not null,
  withdrawn_at timestamptz,
  updated_at timestamptz not null default now(),
  primary key (company_id, user_id)
);

-- Hàm SECURITY DEFINER thuộc tms_owner: tms_app không sở hữu bảng nên không tự tạo/xoá phân vùng được (Đ-09)
create or replace function tracking.ensure_location_partitions(months_ahead int default 2)
returns int
language plpgsql
security definer
set search_path = pg_catalog, public, tracking
as $$
declare
  base_month date := date_trunc('month', now() at time zone 'UTC')::date;
  m int;
  part_start date;
  part_end date;
  part_name text;
  created_count int := 0;
begin
  for m in -1..greatest(months_ahead, 1) loop
    part_start := (base_month + make_interval(months => m))::date;
    part_end := (base_month + make_interval(months => m + 1))::date;
    part_name := 'location_points_y' || to_char(part_start, 'YYYY') || 'm' || to_char(part_start, 'MM');
    if to_regclass('tracking.' || part_name) is null then
      execute format(
        'create table tracking.%I partition of tracking.location_points for values from (%L) to (%L)',
        part_name, part_start::timestamptz, part_end::timestamptz);
      created_count := created_count + 1;
    end if;
  end loop;
  return created_count;
end;
$$;

-- Từ chối nếu chưa lưu đường đi rút gọn (trip_tracks) của các chuyến trong tháng; bảng trip_tracks thuộc P13/P14,
-- chưa có thì không xoá gì (Đ-09).
create or replace function tracking.drop_location_partition(month date)
returns int
language plpgsql
security definer
set search_path = pg_catalog, public, tracking
as $$
declare
  part_start date := date_trunc('month', month)::date;
  part_name text := 'location_points_y' || to_char(date_trunc('month', month), 'YYYY')
                    || 'm' || to_char(date_trunc('month', month), 'MM');
begin
  if to_regclass('tracking.trip_tracks') is null then
    raise exception 'tracking.trip_tracks chưa có: không được xoá phân vùng %', part_name
      using errcode = 'P0001';
  end if;
  if to_regclass('tracking.' || part_name) is null then
    return 0;
  end if;
  execute format('drop table tracking.%I', part_name);
  return 1;
end;
$$;

revoke all on function tracking.ensure_location_partitions(int) from public;
revoke all on function tracking.drop_location_partition(date) from public;
grant execute on function tracking.ensure_location_partitions(int) to tms_app;
grant execute on function tracking.drop_location_partition(date) to tms_app;

select tracking.ensure_location_partitions(2);
