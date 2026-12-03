-- Đồng ý xử lý dữ liệu vị trí của tài xế theo Đ-05 (PLT-06, BR-28).

create table identity.consents (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  user_id uuid not null references identity.users (id),
  policy_version text not null,
  granted_at timestamptz not null,
  withdrawn_at timestamptz,
  device_id uuid,
  ip inet,
  created_at timestamptz not null default now()
);

-- Mỗi người chỉ có một đồng ý còn hiệu lực
create unique index uq_consents_active on identity.consents (user_id) where withdrawn_at is null;
create index ix_consents_company_user on identity.consents (company_id, user_id, granted_at desc);
