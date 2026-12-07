-- Việc xuất file (đơn hàng ra Excel; dùng lại cho bảng kê, báo cáo): shared.export_jobs (tab 3 § shared, Đ-26, Đ-09).
-- File lưu ở bucket proofs, prefix exports/ (quyết định điểm chặn P08-T06); S3 tự xoá sau 7 ngày (lifecycle rule).

create table shared.export_jobs (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  created_at timestamptz not null default now(),
  created_by uuid,
  updated_at timestamptz not null default now(),
  updated_by uuid,
  version bigint not null default 0,
  kind text not null check (kind in ('ORDERS_XLSX','STATEMENT_XLSX','STATEMENT_PDF','REPORT_XLSX','DRIVER_DATA_ZIP')),
  params jsonb not null,
  status text not null default 'QUEUED' check (status in ('QUEUED','RUNNING','DONE','FAILED')),
  s3_key text,
  error_code text,
  finished_at timestamptz
);

create index ix_export_jobs_company_created on shared.export_jobs (company_id, created_at desc);

-- Việc dọn hằng ngày xoá việc xuất quá 7 ngày (tab 1, Đ-09)
grant delete on shared.export_jobs to tms_app;
