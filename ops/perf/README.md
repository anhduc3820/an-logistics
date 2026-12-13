# Hiệu năng (`ops/perf`)

- `explain.sql`: `EXPLAIN (ANALYZE, BUFFERS)` cho 10 truy vấn của màn hình chính trên dữ liệu một năm (P17-T03). Nạp dữ liệu bằng `ops/seed/run.sh --days=365`, chạy `psql "$DATABASE_URL" -f ops/perf/explain.sql`, ghi kết quả (trước/sau khi thêm chỉ mục) vào `docs/runbooks/hieu-nang-truy-van.md`.
- `k6/`: kịch bản tải của P17-T04 (xem `k6/README.md`).
