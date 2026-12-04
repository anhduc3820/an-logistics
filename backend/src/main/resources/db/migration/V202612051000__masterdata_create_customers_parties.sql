-- Khách hàng và bên gửi/nhận theo Đ-14 (MDM-04). Extension pg_trgm đã cài sẵn ở schema public.

create table masterdata.customers (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  created_at timestamptz not null default now(), created_by uuid,
  updated_at timestamptz not null default now(), updated_by uuid,
  version bigint not null default 0,
  code text not null,
  name text not null,
  tax_code text,
  contact_name text,
  contact_phone text,
  contact_email text,
  billing_address_text text,
  pickup_min_photos smallint not null default 0,
  delivery_min_photos smallint not null default 1,
  signature_required boolean not null default false,
  document_photo_required boolean not null default false,
  recipient_name_required boolean not null default true,
  paperwork_required boolean not null default false,
  paperwork_return_required boolean not null default false,
  no_share boolean not null default false,
  photo_retention_months smallint,
  archived_at timestamptz,
  unique (company_id, code)
);
create index ix_customers_company on masterdata.customers (company_id, code);
create index ix_customers_name_trgm on masterdata.customers using gin (name gin_trgm_ops);
create index ix_customers_code_trgm on masterdata.customers using gin (code gin_trgm_ops);

create table masterdata.parties (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  created_at timestamptz not null default now(), created_by uuid,
  updated_at timestamptz not null default now(), updated_by uuid,
  version bigint not null default 0,
  customer_id uuid not null references masterdata.customers (id),
  code text,
  name text not null,
  kind text not null check (kind in ('WAREHOUSE', 'FACTORY', 'DEALER', 'STORE', 'PORT', 'OTHER')),
  contact_name text,
  contact_phone text,
  archived_at timestamptz
);
create index ix_parties_customer on masterdata.parties (company_id, customer_id);
create index ix_parties_name_trgm on masterdata.parties using gin (name gin_trgm_ops);
