-- PLT-07: cấu hình thông báo của khách hàng, nguồn ở masterdata; notification giữ bản sao qua sự kiện (Đ-47).
alter table masterdata.customers
  add column notification_email_enabled boolean not null default false,
  add column notification_emails text[] not null default '{}',
  add column notification_events text[] not null default '{}'
    check (notification_events <@ array['PICKED_UP','DELIVERED','DELIVERY_FAILED','STATEMENT_READY']::text[]);
