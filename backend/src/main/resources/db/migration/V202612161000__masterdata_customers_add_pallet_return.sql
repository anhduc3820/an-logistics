-- MDM-09 (một phần), Đ-50: khách có thu hồi vỏ pallet ở việc giao (BR-33)
alter table masterdata.customers
  add column pallet_return_required boolean not null default false;
