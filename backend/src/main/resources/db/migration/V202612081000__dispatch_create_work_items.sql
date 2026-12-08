-- Việc cần xử lý (tab 3 § Điều phối; DSP-03). tms_app không có DELETE.

create table dispatch.work_items (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  created_at timestamptz not null default now(),
  created_by uuid,
  updated_at timestamptz not null default now(),
  updated_by uuid,
  version bigint not null default 0,
  type text not null check (type in ('STOP_ISSUE','INCIDENT','SOS','SYNC_CONFLICT',
        'DATA_ANOMALY','TRIP_UNSEEN','EDIT_APPROVAL')),
  severity text not null check (severity in ('LOW','NORMAL','HIGH','CRITICAL')),
  status text not null default 'OPEN' check (status in ('OPEN','IN_PROGRESS','CLOSED')),
  title text not null,
  trip_id uuid,
  stop_id uuid,
  order_id uuid,
  source_ref_type text,
  source_ref_id uuid,
  assignee_user_id uuid,
  opened_at timestamptz not null default now(),
  closed_at timestamptz,
  resolution_note text
);

create index ix_work_items_open on dispatch.work_items (company_id, status, opened_at) where status <> 'CLOSED';
create index ix_work_items_trip on dispatch.work_items (trip_id, type) where trip_id is not null;
