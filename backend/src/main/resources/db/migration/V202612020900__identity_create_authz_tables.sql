-- Phân quyền: DDL Đ-13 (users, permissions, roles, user_branches) và Đ-23 (casbin_rule, authz_policy_version).
-- user_sessions làm ở P04-T01. Không có role_permissions, user_roles (ADR-21).
create table identity.users (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  created_at timestamptz not null default now(), created_by uuid,
  updated_at timestamptz not null default now(), updated_by uuid,
  version bigint not null default 0,
  phone text not null unique,            -- E.164; duy nhất toàn hệ thống
  full_name text not null,
  password_hash text not null,           -- Argon2id
  must_change_password boolean not null default true,
  status text not null default 'ACTIVE' check (status in ('ACTIVE','DISABLED')),
  failed_login_count smallint not null default 0,
  locked_until timestamptz,
  last_login_at timestamptz
);
create index ix_users_company on identity.users (company_id);

create table identity.permissions (
  code text primary key, module text not null, description text not null
);

create table identity.roles (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  created_at timestamptz not null default now(), created_by uuid,
  updated_at timestamptz not null default now(), updated_by uuid,
  version bigint not null default 0,
  code text not null, name text not null, is_system boolean not null default false,
  archived_at timestamptz,
  unique (company_id, code)
);

create table identity.user_branches (    -- không có dòng nào = thấy mọi chi nhánh
  user_id uuid not null references identity.users (id),
  branch_id uuid not null,
  company_id uuid not null,
  primary key (user_id, branch_id)
);
create index ix_user_branches_branch on identity.user_branches (branch_id);
create index ix_user_branches_company on identity.user_branches (company_id);

-- bảng chuẩn của Casbin: p: v0 = role_code, v1 = company_id, v2 = permission_code
--                        g: v0 = user_id,   v1 = role_code,  v2 = company_id
create table identity.casbin_rule (
  id bigint generated always as identity primary key,
  ptype varchar(100) not null,
  v0 varchar(100), v1 varchar(100), v2 varchar(100),
  v3 varchar(100), v4 varchar(100), v5 varchar(100)
);
create unique index uq_casbin_rule on identity.casbin_rule (ptype, v0, v1, v2, v3, v4, v5) nulls not distinct;
create index ix_casbin_rule_g_user on identity.casbin_rule (v0) where ptype = 'g';
grant delete on identity.casbin_rule to tms_app;

create table identity.authz_policy_version (
  id smallint primary key default 1 check (id = 1),
  version bigint not null default 0,
  updated_at timestamptz not null default now()
);
insert into identity.authz_policy_version (id, version) values (1, 0);
