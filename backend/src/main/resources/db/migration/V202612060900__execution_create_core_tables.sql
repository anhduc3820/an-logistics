-- Bảng lõi phân hệ execution: driver_events (bất biến), event_locations (phân vùng tháng), shifts, shift_trips,
-- và bảng tra cứu đồng ý consent_lookup (tab 3, Đ-02, Đ-05, Đ-09, Đ-24, Đ-29).

create table execution.driver_events (
  id uuid primary key,
  company_id uuid not null,
  driver_id uuid,
  driver_user_id uuid,
  device_id uuid,
  trip_id uuid,
  stop_id uuid,
  stop_task_id uuid,
  type text not null check (type in (
    'TRIP_SEEN','TRIP_ACCEPTED','TRIP_REJECTED','CHANGE_ACKNOWLEDGED','TRIP_STARTED',
    'STOP_ARRIVED','STOP_WORK_STARTED','TASK_COMPLETED','TASK_ISSUE_REPORTED','TASK_FAILED',
    'STOP_SKIPPED','STOPS_REORDERED','STOP_DEPARTED','TRIP_COMPLETED','INCIDENT_REPORTED',
    'SOS_RAISED','SHIFT_ENDED'
  )),
  payload jsonb not null default '{}',
  device_time timestamptz not null,
  server_time timestamptz not null default now(),
  source text not null check (source in ('DRIVER_APP', 'BACKFILL')),
  entered_by uuid,
  result text not null check (result in ('APPLIED', 'APPLIED_WITH_FLAGS', 'CONFLICT')),
  flags text[] not null default '{}'
);

create index ix_driver_events_trip on execution.driver_events (trip_id, device_time);
create index ix_driver_events_driver_time on execution.driver_events (company_id, driver_user_id, device_time desc);

create function execution.forbid_driver_events_change() returns trigger language plpgsql as
  $$ begin raise exception 'driver_events is append-only'; end $$;

create trigger driver_events_no_update before update or delete on execution.driver_events
  for each row execute function execution.forbid_driver_events_change();

revoke update on execution.driver_events from tms_app;

-- Toạ độ điện thoại tại từng thao tác; phân vùng tháng để xoá theo retention.photo_months (Đ-29)
create table execution.event_locations (
  event_id uuid not null,
  company_id uuid not null,
  device_time timestamptz not null,
  geo geography(Point, 4326) not null,
  accuracy_m real,
  primary key (event_id, device_time)
) partition by range (device_time);

-- Hàm SECURITY DEFINER chạy với quyền tms_owner để tạo trước phân vùng tháng (Đ-09)
create or replace function execution.ensure_event_location_partitions(months_ahead int default 2)
returns int
language plpgsql
security definer
set search_path = pg_catalog, public, execution
as $$
declare
  base_month date := date_trunc('month', now() at time zone 'UTC')::date;
  m int;
  part_start date;
  part_end date;
  part_name text;
  created_count int := 0;
begin
  -- Tạo từ tháng trước (phòng lệch giờ device_time) tới months_ahead tháng sau
  for m in -1..greatest(months_ahead, 1) loop
    part_start := (base_month + make_interval(months => m))::date;
    part_end := (base_month + make_interval(months => m + 1))::date;
    part_name := 'event_locations_y' || to_char(part_start, 'YYYY') || 'm' || to_char(part_start, 'MM');
    if to_regclass('execution.' || part_name) is null then
      execute format(
        'create table execution.%I partition of execution.event_locations for values from (%L) to (%L)',
        part_name,
        part_start::timestamptz,
        part_end::timestamptz
      );
      created_count := created_count + 1;
    end if;
  end loop;
  return created_count;
end;
$$;

create or replace function execution.drop_event_location_partition(older_than_month date)
returns int
language plpgsql
security definer
set search_path = pg_catalog, public, execution
as $$
declare
  cutoff date := date_trunc('month', older_than_month)::date;
  rec record;
  part_month date;
  dropped_count int := 0;
begin
  for rec in
    select c.relname
    from pg_inherits i
    join pg_class c on c.oid = i.inhrelid
    join pg_namespace n on n.oid = c.relnamespace
    where i.inhparent = 'execution.event_locations'::regclass
      and n.nspname = 'execution'
      and c.relname ~ '^event_locations_y[0-9]{4}m[0-9]{2}$'
  loop
    part_month := to_date(substr(rec.relname, 18, 4) || substr(rec.relname, 23, 2) || '01', 'YYYYMMDD');
    if part_month < cutoff then
      execute format('drop table execution.%I', rec.relname);
      dropped_count := dropped_count + 1;
    end if;
  end loop;
  return dropped_count;
end;
$$;

grant execute on function execution.ensure_event_location_partitions(int) to tms_app;
grant execute on function execution.drop_event_location_partition(date) to tms_app;

select execution.ensure_event_location_partitions(2);

-- Ca làm việc của tài xế (BR-27, Đ-29)
create table execution.shifts (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  driver_id uuid,
  driver_user_id uuid not null,
  started_at timestamptz not null,
  last_activity_at timestamptz not null,
  ended_at timestamptz,
  end_reason text check (end_reason in ('DRIVER', 'AUTO_IDLE', 'DISPATCHER')),
  created_at timestamptz not null default now(),
  created_by uuid,
  updated_at timestamptz not null default now(),
  updated_by uuid,
  version bigint not null default 0
);

create unique index uq_shifts_open_driver
  on execution.shifts (company_id, driver_user_id)
  where ended_at is null;

-- Nối ca và chuyến (Đ-05)
create table execution.shift_trips (
  shift_id uuid not null references execution.shifts(id),
  trip_id uuid not null,
  company_id uuid not null,
  primary key (shift_id, trip_id)
);

-- Bảng tra cứu đồng ý xử lý vị trí (Đ-24: cập nhật từ ConsentGranted / ConsentWithdrawn, không gọi identity)
create table execution.consent_lookup (
  company_id uuid not null,
  user_id uuid not null,
  policy_version text not null,
  granted_at timestamptz not null,
  withdrawn_at timestamptz,
  updated_at timestamptz not null default now(),
  primary key (company_id, user_id)
);
