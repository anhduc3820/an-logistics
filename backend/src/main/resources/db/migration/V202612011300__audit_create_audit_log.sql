-- Nhật ký thao tác (PLT-04, BR-30): DDL theo tab 3 § Nhật ký thao tác (audit).
create table audit.audit_log (
  id bigint generated always as identity primary key,
  company_id uuid not null,
  occurred_at timestamptz not null default now(),
  actor_user_id uuid, actor_roles text[],
  action text not null,                 -- vd. ORDER_CANCELLED, PERIOD_CLOSED
  entity_type text not null, entity_id uuid,
  before jsonb, after jsonb,
  reason_code text, reason_text text,
  request_id text, ip inet, user_agent text
);
-- chặn sửa, xoá ở mức cơ sở dữ liệu
create function audit.forbid_change() returns trigger language plpgsql as
  $$ begin raise exception 'audit_log is append-only'; end $$;
create trigger audit_log_no_update before update or delete on audit.audit_log
  for each row execute function audit.forbid_change();

-- tab 3 § Quyền cơ sở dữ liệu: tms_app chỉ SELECT, INSERT trên audit_log.
-- Default privileges của schema (V202612010900) cấp cả UPDATE, nên thu hồi ở đây.
revoke update on audit.audit_log from tms_app;
