-- P26-T04, Đ-51: ghi lại ảnh đã bị xoá khỏi S3 quá hạn. execution.proofs chỉ ghi thêm (Đ-03) nên đánh dấu ở bảng riêng.
create table execution.proof_purges (
  proof_id uuid primary key,
  company_id uuid not null,
  purged_at timestamptz not null
);

create index ix_proof_purges_company on execution.proof_purges (company_id);
create index ix_proofs_company_captured on execution.proofs (company_id, captured_at);
