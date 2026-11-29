-- DDL theo Đ-13 (docs/dinh-chinh-dac-ta.md), thêm cột của Đ-18 cho giấy vận tải.
create table shared.companies (
  id uuid primary key default uuidv7(),
  code text not null unique,
  name text not null,
  tax_code text,
  transport_license_no text,          -- số giấy phép kinh doanh vận tải (Đ-18)
  address_text text,                  -- Đ-18
  phone text,                         -- Đ-18
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  version bigint not null default 0
);

create table shared.branches (
  id uuid primary key default uuidv7(),
  company_id uuid not null references shared.companies (id),
  created_at timestamptz not null default now(), created_by uuid,
  updated_at timestamptz not null default now(), updated_by uuid,
  version bigint not null default 0,
  code text not null,
  name text not null,
  address_text text,
  archived_at timestamptz,
  unique (company_id, code)
);
-- khoá ngoại cần chỉ mục riêng (tab 3 § Chỉ mục); unique (company_id, code) đã có company_id đứng đầu
