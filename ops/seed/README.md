# Dữ liệu giả lập (`ops/seed`)

Script `run.sh` và `seed.sql` dựng bộ dữ liệu demo idempotent cho môi trường `local` và `staging` (chỉ chạy khi đặt `TMS_ENV=local` hoặc `staging`; trên `staging` nên truyền `DEMO_PASSWORD_HASH` riêng vì mật khẩu demo mặc định ghi công khai trong kho):

- Công ty `ANL`, 2 chi nhánh (`HCM`, `BDG`).
- 5 tài khoản demo cho 5 vai trò (`+84900000001`…`+84900000005`).
- 5 loại xe, 30 xe đội nhà kèm giấy tờ còn hạn, 60 tài xế giả lập kèm GPLX (`LAW_2024` & `LEGACY_2017`).
- 40 khách hàng, 40 bên gửi/nhận, 40 hợp đồng, 300 địa điểm quanh TP.HCM, 2 nhà xe thuê ngoài (`NX-DEMO-01`, `NX-DEMO-02`).
- Thông tin công ty giả lập cho giấy vận tải; đơn `DH-DEMO-0001` và chuyến `CX-DEMO-0001` đã gửi cho tài xế `+84900000005` để thử app tài xế.

## Cách chạy

```bash
export DATABASE_URL="postgres://tms_app:<password>@localhost:5432/tms"
TMS_ENV=local bash ops/seed/run.sh
```

> Lưu ý: Nhập danh mục từ file Excel của khách hàng đang **chặn** chờ file mẫu thật từ chủ dự án (P05-T08).

## Dữ liệu một năm (P17-T03)

Để đo hiệu năng truy vấn (`ops/perf/explain.sql`) và thử bảng kê trên khối lượng thật, nạp thêm dữ liệu giả lập một năm sau khi đã chạy seed thường:

```bash
export TMS_OWNER_DATABASE_URL="postgres://tms_owner:<password>@localhost:5432/tms"
TMS_ENV=local bash ops/seed/run.sh --days=365            # 250 chuyến/ngày mặc định
TMS_ENV=local bash ops/seed/run.sh --days=30 --trips-per-day=50   # bản nhẹ
psql "$TMS_OWNER_DATABASE_URL" -f ops/seed/seed-year-clean.sql      # xoá dữ liệu SIM-*
```

Mỗi chuyến có một đơn, một điểm giao, một việc giao (mã `SIM-*`); vị trí thiết bị của 30 xe mỗi 15 giây trong 10 giờ/ngày (khoảng 26 triệu dòng cho 365 ngày), nội suy giữa hai địa điểm trong danh mục: **không phải đường đi thật**. Chưa có sự kiện tài xế, ảnh, bảng kê. 250 chuyến/ngày trên 30 xe là con số của tab 9, nên mỗi xe chạy khoảng 8 chuyến ngắn mỗi ngày.
