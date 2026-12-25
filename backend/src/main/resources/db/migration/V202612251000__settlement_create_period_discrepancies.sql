-- Thay đổi đến sau khi kỳ đã chốt: dòng của kỳ giữ nguyên, khác biệt ghi ở đây để Kế toán quyết (BR-24, Đ-68).
-- changed_fields = [{field, before, after}]; không chứa tên người nhận, chỉ ghi là có đổi.
-- line_checksum = băm của dòng dựng lại, để phân biệt hai thay đổi mà changed_fields nêu giống nhau.
create table settlement.period_discrepancies (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  created_at timestamptz not null default now(),
  created_by uuid,
  updated_at timestamptz not null default now(),
  updated_by uuid,
  version bigint not null default 0,
  period_id uuid not null references settlement.settlement_periods(id),
  period_version int not null,
  order_id uuid not null,
  source_event_id uuid not null,
  source_event_type text not null,
  changed_fields jsonb not null,
  line_checksum text not null,
  detected_at timestamptz not null,
  status text not null default 'OPEN' check (status in ('OPEN','RESOLVED','IGNORED')),
  resolved_by uuid,
  resolved_at timestamptz,
  note text,
  check ((status = 'OPEN') = (resolved_at is null))
);

create index ix_period_discrepancies_status
  on settlement.period_discrepancies (company_id, status, detected_at);
create unique index ux_period_discrepancies_open
  on settlement.period_discrepancies (period_id, order_id) where status = 'OPEN';
