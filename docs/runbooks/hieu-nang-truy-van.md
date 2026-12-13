# Hiệu năng truy vấn trên dữ liệu một năm

Cách đo: `ops/seed/run.sh --days=365` rồi `psql "$DATABASE_URL" -f ops/perf/explain.sql` (10 truy vấn của màn hình chính). Mục tiêu: dưới khoảng 100 ms mỗi câu trên máy mức A (`t4g.medium`). Câu chậm hơn: thêm chỉ mục bằng migration mới (không sửa migration cũ), ghi trước/sau vào bảng dưới.

**Trạng thái: chưa đo.** Máy phát triển chưa có Docker/PostGIS và `staging` chưa được dựng (P03 chờ `terraform apply`). Điền bảng khi chạy trên staging.

| # | Truy vấn | Thời gian trước (ms) | Chỉ mục thêm | Thời gian sau (ms) |
| --- | --- | --- | --- | --- |
| 1 | Danh sách đơn | | | |
| 2 | Danh sách đơn lọc trạng thái, khách | | | |
| 3 | Tìm đơn theo mã (trgm) | | | |
| 4 | Bảng điều phối | | | |
| 5 | Bản đồ đội xe | | | |
| 6 | Km thiết bị của một xe | | | |
| 7 | Danh sách kỳ bảng kê | | | |
| 8 | Báo cáo: chuyến theo ngày | | | |
| 9 | Báo cáo: thời gian tại điểm | | | |
| 10 | Báo cáo: đơn | | | |
