-- Sự cố và SOS (DRV-08, DDL Đ-05). trip_id để trống được: SOS gửi trong ca khi không có chuyến đang chạy (Đ-41).

create table execution.incidents (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  event_id uuid not null references execution.driver_events(id),
  trip_id uuid,
  vehicle_id uuid,
  driver_id uuid,
  is_sos boolean not null default false,
  incident_type text,
  note text,
  geo geography(Point, 4326),
  occurred_at timestamptz not null,
  created_at timestamptz not null default now()
);

create index ix_incidents_trip on execution.incidents (company_id, trip_id);
create index ix_incidents_event on execution.incidents (event_id);

create function execution.forbid_incidents_change() returns trigger language plpgsql as
  $$ begin raise exception 'incidents is append-only'; end $$;

create trigger incidents_no_update before update or delete on execution.incidents
  for each row execute function execution.forbid_incidents_change();

revoke update on execution.incidents from tms_app;
