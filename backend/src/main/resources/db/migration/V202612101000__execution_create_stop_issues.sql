-- Ngoại lệ tại điểm (DRV-06, BR-13; DDL Đ-05). Chỉ ghi thêm; việc xử lý nằm ở dispatch.work_items.

create table execution.stop_issues (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  event_id uuid not null references execution.driver_events(id),
  trip_id uuid not null,
  stop_id uuid not null,
  stop_task_id uuid not null,
  order_id uuid not null,
  issue_type text not null check (issue_type in
    ('NOT_READY','SHORT','OVER','WRONG_GOODS','DAMAGED','PARTIAL_REJECT')),
  reason_code text not null,
  note text,
  created_at timestamptz not null default now()
);

create index ix_stop_issues_trip on execution.stop_issues (company_id, trip_id);
create index ix_stop_issues_stop_task on execution.stop_issues (stop_task_id);
create index ix_stop_issues_event on execution.stop_issues (event_id);

create table execution.stop_issue_items (
  stop_issue_id uuid not null references execution.stop_issues(id),
  seq smallint not null,
  order_item_id uuid,
  expected_qty numeric(12,3),
  actual_qty numeric(12,3) not null,
  unit text,
  primary key (stop_issue_id, seq)
);

create function execution.forbid_stop_issues_change() returns trigger language plpgsql as
  $$ begin raise exception 'stop_issues is append-only'; end $$;

create trigger stop_issues_no_update before update or delete on execution.stop_issues
  for each row execute function execution.forbid_stop_issues_change();
create trigger stop_issue_items_no_update before update or delete on execution.stop_issue_items
  for each row execute function execution.forbid_stop_issues_change();

revoke update on execution.stop_issues, execution.stop_issue_items from tms_app;
