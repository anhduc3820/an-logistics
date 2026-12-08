# Dữ liệu giả lập (`ops/seed`)

Script `run.sh` và `seed.sql` dựng bộ dữ liệu demo idempotent cho môi trường `local` và `staging` (từ chối chạy nếu `TMS_ENV=prod`):

- Công ty `ANL`, 2 chi nhánh (`HCM`, `BDG`).
- 5 tài khoản demo cho 5 vai trò (`+84900000001`…`+84900000005`).
- 5 loại xe, 30 xe đội nhà kèm giấy tờ còn hạn, 60 tài xế giả lập kèm GPLX (`LAW_2024` & `LEGACY_2017`).
- 40 khách hàng, 40 bên gửi/nhận, 40 hợp đồng, 300 địa điểm quanh TP.HCM.
- Thông tin công ty giả lập cho giấy vận tải; đơn `DH-DEMO-0001` và chuyến `CX-DEMO-0001` đã gửi cho tài xế `+84900000005` để thử app tài xế.

## Cách chạy

```bash
export DATABASE_URL="postgres://tms_app:<password>@localhost:5432/tms"
bash ops/seed/run.sh
```

> Lưu ý: Nhập danh mục từ file Excel của khách hàng đang **chặn** chờ file mẫu thật từ chủ dự án (P05-T08).
