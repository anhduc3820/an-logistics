-- MDM-09 (một phần), Đ-50, BR-33: cờ chép từ khách lúc gửi chuyến (Đ-24), số pallet giao và vỏ thu về ghi lúc hoàn thành
alter table dispatch.stop_tasks
  add column pallet_return_required boolean not null default false,
  add column pallets_delivered integer check (pallets_delivered is null or pallets_delivered >= 0),
  add column pallets_returned integer check (pallets_returned is null or pallets_returned >= 0);
