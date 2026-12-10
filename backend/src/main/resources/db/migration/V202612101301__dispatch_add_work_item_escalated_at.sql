-- Leo thang SOS đúng một lần (Đ-19).

alter table dispatch.work_items add column escalated_at timestamptz;

create index ix_work_items_sos_waiting on dispatch.work_items (company_id, opened_at)
  where type = 'SOS' and status = 'OPEN' and escalated_at is null;
