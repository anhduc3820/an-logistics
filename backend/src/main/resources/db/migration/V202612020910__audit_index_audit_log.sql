-- Tra cứu nhật ký theo công ty, đối tượng, người, thời gian (tab 4 GET /audit-log; PLT-04). actor_user_id, entity_id
-- tham chiếu phân hệ khác nên có chỉ mục (tab 3 § Chỉ mục).
create index ix_audit_log_company_time on audit.audit_log (company_id, occurred_at desc, id desc);
create index ix_audit_log_entity on audit.audit_log (company_id, entity_type, entity_id);
create index ix_audit_log_actor on audit.audit_log (company_id, actor_user_id, occurred_at desc);
