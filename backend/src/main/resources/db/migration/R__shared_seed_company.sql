-- Dữ liệu khởi tạo "chỉ thêm khi chưa có" (tab 3 § Migration): quản trị sửa được, Flyway không ghi đè.
-- Mã và tên là giá trị mẫu; quản trị đổi qua giao diện ở P05.
insert into shared.companies (code, name)
values ('ANL', 'An Logistics Vina')
on conflict (code) do nothing;

insert into shared.branches (company_id, code, name)
select id, 'HCM', 'Trụ sở'
from shared.companies
where code = 'ANL'
on conflict (company_id, code) do nothing;
