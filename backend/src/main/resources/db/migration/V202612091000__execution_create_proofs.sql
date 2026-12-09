-- Bảng bằng chứng ảnh và chữ ký execution.proofs (tab 3 § Thực hiện chuyến, Đ-03, Đ-29).
-- Chỉ ghi thêm: tms_app chỉ có SELECT, INSERT (tab 3 § Quyền cơ sở dữ liệu).

create table execution.proofs (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  event_id uuid not null references execution.driver_events(id),
  stop_task_id uuid,
  kind text not null check (kind in ('PHOTO','SIGNATURE','DOCUMENT_PHOTO','ODOMETER_PHOTO')),
  s3_key text not null,
  sha256 text not null,
  content_type text not null,
  bytes int not null check (bytes > 0),
  capture_fallback boolean not null default false,
  captured_at timestamptz not null,
  created_at timestamptz not null default now()
);

create index ix_proofs_event on execution.proofs (event_id);
create index ix_proofs_stop_task on execution.proofs (stop_task_id) where stop_task_id is not null;
create index ix_proofs_company_created on execution.proofs (company_id, created_at);

create function execution.forbid_proofs_change() returns trigger language plpgsql as
  $$ begin raise exception 'proofs is append-only'; end $$;

create trigger proofs_no_update before update or delete on execution.proofs
  for each row execute function execution.forbid_proofs_change();

revoke update on execution.proofs from tms_app;
