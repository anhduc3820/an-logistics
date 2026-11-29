-- Bảng của thư viện ShedLock (tab 3 dòng 329: nằm ở schema shared, cấu trúc theo thư viện).
-- DDL theo tài liệu ShedLock cho PostgreSQL (JdbcTemplateLockProvider).
create table shared.shedlock (
  name varchar(64) not null,
  lock_until timestamp not null,
  locked_at timestamp not null,
  locked_by varchar(255) not null,
  primary key (name)
);

-- bảng kỹ thuật: tms_app được xoá (tab 3 § Quyền cơ sở dữ liệu)
grant delete on shared.shedlock to tms_app;
