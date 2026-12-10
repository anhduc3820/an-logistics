-- Phân hệ đối soát (settlement): kỳ đối soát, dòng bảng kê, phiên bản bất biến, đề nghị mở lại, đường dẫn ảnh /p/
-- và bảng chiếu sự kiện nội bộ (tab 3 § Đối soát, Đ-05, Đ-09, Đ-43).

create table settlement.settlement_periods (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  created_at timestamptz not null default now(),
  created_by uuid,
  updated_at timestamptz not null default now(),
  updated_by uuid,
  version bigint not null default 0,
  customer_id uuid not null,
  contract_id uuid,
  period_start date not null,
  period_end date not null,
  status text not null default 'OPEN' check (status in ('OPEN','CLOSED','REOPEN_REQUESTED')),
  current_version int not null default 0,
  customer_confirmed_on date,
  customer_confirmed_by text,
  customer_confirmation_note text,
  check (period_start <= period_end),
  unique nulls not distinct (company_id, customer_id, contract_id, period_start)
);

create index ix_settlement_periods_company_status
  on settlement.settlement_periods (company_id, status, period_start desc);
create index ix_settlement_periods_customer
  on settlement.settlement_periods (company_id, customer_id, period_start desc);
create index ix_settlement_periods_contract
  on settlement.settlement_periods (contract_id) where contract_id is not null;

-- Dòng bảng kê đang làm việc; period_id để trống khi chờ chứng từ gốc (PAPERWORK_RECEIVED, Đ-43).
create table settlement.statement_lines (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  created_at timestamptz not null default now(),
  created_by uuid,
  updated_at timestamptz not null default now(),
  updated_by uuid,
  version bigint not null default 0,
  period_id uuid references settlement.settlement_periods(id),
  customer_id uuid not null,
  contract_id uuid,
  order_id uuid not null,
  trip_id uuid,
  data jsonb not null,
  flags text[] not null default '{}',
  unique (company_id, order_id),
  unique nulls not distinct (period_id, order_id)
);

create index ix_statement_lines_period
  on settlement.statement_lines (period_id) where period_id is not null;
create index ix_statement_lines_awaiting_paperwork
  on settlement.statement_lines (company_id, customer_id) where period_id is null;
create index ix_statement_lines_trip
  on settlement.statement_lines (company_id, trip_id) where trip_id is not null;

-- Phiên bản bảng kê đã chốt: bất biến sau khi ghi (ADR-13, BR-24, tab 3 § Quyền cơ sở dữ liệu).
create table settlement.statement_versions (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  period_id uuid not null references settlement.settlement_periods(id),
  version_no int not null,
  closed_at timestamptz not null,
  closed_by uuid not null,
  line_count int not null,
  checksum text not null,
  lines jsonb not null,
  unique (period_id, version_no)
);

create function settlement.forbid_version_change() returns trigger language plpgsql as
  $$ begin raise exception 'statement_versions is append-only'; end $$;

create trigger statement_versions_no_update before update or delete on settlement.statement_versions
  for each row execute function settlement.forbid_version_change();

revoke update on settlement.statement_versions from tms_app;

-- Đề nghị mở lại kỳ (BR-25, Đ-05); người duyệt phải khác người đề nghị.
create table settlement.period_reopen_requests (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  created_at timestamptz not null default now(),
  created_by uuid,
  updated_at timestamptz not null default now(),
  updated_by uuid,
  version bigint not null default 0,
  period_id uuid not null references settlement.settlement_periods(id),
  reason_code text not null,
  reason_text text,
  status text not null default 'PENDING' check (status in ('PENDING','APPROVED','REJECTED')),
  decided_by uuid,
  decided_at timestamptz,
  decision_note text,
  check (decided_by is null or decided_by <> created_by)
);

create index ix_period_reopen_requests_period
  on settlement.period_reopen_requests (period_id, created_at desc);

-- Đường dẫn ảnh có hạn trong bảng kê (/p/{code}, Đ-05, Đ-09, Đ-25).
create table settlement.photo_links (
  code text primary key,
  company_id uuid not null,
  proof_id uuid not null,
  s3_key text not null,
  expires_at timestamptz not null,
  created_at timestamptz not null default now()
);

create index ix_photo_links_expires on settlement.photo_links (expires_at);
create index ix_photo_links_proof on settlement.photo_links (company_id, proof_id);

grant delete on settlement.photo_links to tms_app;

-- Bảng chiếu sự kiện nội bộ để chịu được thứ tự đến bất kỳ giữa OrderCompleted, StopTaskCompleted,
-- TripCompleted, BillableFactsRecorded, CorrectionApplied và PaperworkStatusChanged (ADR-13, Đ-07, Đ-08).
create table settlement.trip_snapshots (
  trip_id uuid primary key,
  company_id uuid not null,
  trip_data jsonb,
  facts_revision int not null default 0,
  facts_data jsonb,
  edited boolean not null default false,
  updated_at timestamptz not null default now()
);

create index ix_trip_snapshots_company on settlement.trip_snapshots (company_id);

create table settlement.order_snapshots (
  order_id uuid primary key,
  company_id uuid not null,
  order_data jsonb,
  cancel_reason_code text,
  late_cancel boolean,
  stop_tasks jsonb not null default '[]',
  paperwork_status text,
  paperwork_received_at timestamptz,
  trip_ids uuid[] not null default '{}',
  updated_at timestamptz not null default now()
);

create index ix_order_snapshots_trips on settlement.order_snapshots using gin (trip_ids);
