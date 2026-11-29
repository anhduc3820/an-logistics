-- DDL theo Đ-05 (docs/dinh-chinh-dac-ta.md).

-- Bộ đếm mã hiển thị theo tháng giờ Việt Nam (DH-yymm-nnnnn, CX-yymm-nnnnn; ADR-14, Đ-27)
-- Tăng bằng: insert … on conflict (company_id, prefix, yymm) do update set last_value = last_value + 1 returning last_value
create table shared.code_counters (
  company_id uuid not null,
  prefix text not null check (prefix in ('DH', 'CX')),
  yymm char(4) not null,
  last_value integer not null,
  primary key (company_id, prefix, yymm)
);

-- Khoá chống gửi trùng (Idempotency-Key, giữ 24 giờ). Cùng khoá mà request_hash khác thì trả 409 DUPLICATE
create table shared.idempotency_keys (
  user_id uuid not null, key uuid not null,
  company_id uuid not null,
  request_method text not null, request_path text not null, request_hash text not null,
  response_status smallint, response_body jsonb,
  created_at timestamptz not null default now(),
  primary key (user_id, key)
);

-- bảng kỹ thuật: tms_app được xoá (Đ-09)
grant delete on shared.idempotency_keys to tms_app;
