-- P26-T04, Đ-51: hạn lưu ảnh riêng của khách, chép vào việc lúc gửi chuyến (Đ-24); trống thì dùng retention.photo_months
alter table dispatch.stop_tasks
  add column photo_retention_months smallint check (photo_retention_months is null or photo_retention_months between 1 and 120);
