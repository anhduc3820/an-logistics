# Kiểm thử tải (k6)

Kịch bản và cách chạy: `ops/perf/k6/README.md`. Tiêu chí (tab 9): 60 tài xế gửi sự kiện, 15 người dùng web, 30 xe gửi vị trí mỗi 15 giây, 1 giờ, p95 API < 300 ms, không lỗi, chạy trên máy giống mức A trước M6.

**Trạng thái: chưa chạy** (chờ `staging` mức A, P03). Điền sau khi chạy:

| Mục | Giá trị |
| --- | --- |
| Ngày chạy | |
| Máy (loại EC2, dung lượng dữ liệu) | |
| p95 `http_req_duration` (ms) | |
| Tỷ lệ `http_req_failed` | |
| p95 theo tên (`driver_events_batch`, `dispatch_board`, `fleet_map`, `orders_list`, `vehicle_location_samples`) | |
| CPU / bộ nhớ cao nhất | |
| Kết luận (đạt / không đạt, việc phải làm) | |
