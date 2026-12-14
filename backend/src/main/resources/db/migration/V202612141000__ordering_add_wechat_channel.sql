-- Đ-48: kênh nhận đơn WeChat.
alter table ordering.orders drop constraint orders_source_channel_check;
alter table ordering.orders add constraint orders_source_channel_check
  check (source_channel in ('PHONE','ZALO','WECHAT','EMAIL','OTHER'));
