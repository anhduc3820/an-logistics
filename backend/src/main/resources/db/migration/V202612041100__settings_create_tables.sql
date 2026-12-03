-- Tham số cài đặt và danh mục lý do theo Đ-12, Đ-13 (PLT-05).

create table settings.settings (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  created_at timestamptz not null default now(), created_by uuid,
  updated_at timestamptz not null default now(), updated_by uuid,
  version bigint not null default 0,
  key text not null,
  value jsonb not null,
  unique (company_id, key)
);

create table settings.reason_codes (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  created_at timestamptz not null default now(), created_by uuid,
  updated_at timestamptz not null default now(), updated_by uuid,
  version bigint not null default 0,
  group_code text not null check (group_code in
    ('ORDER_EDIT','CANCEL','RESCHEDULE','FAILED','REJECT','ISSUE','SKIP','INCIDENT','BACKFILL','EDIT','REOPEN')),
  code text not null,
  label text not null,
  requires_photo boolean not null default false,
  requires_note boolean not null default false,
  sort_order smallint not null default 0,
  archived_at timestamptz,
  unique (company_id, group_code, code)
);
create index ix_reason_codes_company_group on settings.reason_codes (company_id, group_code, sort_order);
