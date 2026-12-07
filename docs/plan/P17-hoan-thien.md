# P17 · Dọn dữ liệu, kiểm thử tải, đủ 10 luồng đầu cuối, khôi phục thử, tài liệu

> Đợt 7 (tuần 17) · Mốc M6 · Chức năng: đủ 40 · Cần xong trước: P00…P16 · Nhánh gợi ý: `chore/P17-*`

## Mục tiêu

Đưa hệ thống tới trạng thái phát hành cho toàn bộ tài xế: dữ liệu được dọn đúng hạn, chịu được tải mục tiêu, đủ kiểm thử bắt buộc, khôi phục được từ sao lưu, có tài liệu API, vận hành và hướng dẫn sử dụng.

## Đọc trước (bắt buộc)

- `docs/09-quy-chuan-phat-trien.md` § Chiến lược kiểm thử (dòng Tải, Đầu cuối), 10 luồng đầu cuối, § Dữ liệu giả lập, § Definition of Done
- `docs/03-co-so-du-lieu.md` § Khối lượng, phân vùng và thời hạn lưu, § Chỉ mục cần có ngay từ đầu
- `docs/01-kien-truc.md` § Việc chạy nền (việc dọn 03:00)
- `docs/07-bao-mat.md` § Dữ liệu cá nhân (xoá đúng hạn, xuất dữ liệu của một tài xế `DRIVER_DATA_ZIP`)
- `docs/08-ha-tang-van-hanh.md` § Sao lưu và khôi phục, § Giám sát và cảnh báo, § Báo cáo vận hành hằng tháng
- `docs/dinh-chinh-dac-ta.md` Đ-09, Đ-29

## Task

### P17-T01 · Việc dọn dữ liệu hằng ngày 03:00

- `location_points` > `retention.location_months`: trước khi xoá phân vùng, lưu đường đi rút gọn từng chuyến vào `tracking.trip_tracks` (`ST_Simplify`, ~20 m), rồi `DROP` phân vùng qua hàm `SECURITY DEFINER`.
- `event_locations` và ảnh S3 > `retention.photo_months` (bỏ qua khách có hạn riêng); bảng kỹ thuật: `idempotency_keys` > 24 giờ, `provider_raw_samples` > 7 ngày, `export_jobs` > 7 ngày, `user_sessions` > 90 ngày, `photo_links` hết hạn, `rate_limit_buckets`, `event_publication` hoàn tất > 30 ngày, `processed_events` > 30 ngày (Đ-31).
- Số đo + cảnh báo nếu việc dọn không chạy (bắt buộc, tab 7): số đo tên `tms.*` thì ứng dụng tự đẩy; cảnh báo 48 giờ thêm vào `infra/terraform/modules/tms-env/alarms.tf`.
- Kiểm thử: mỗi loại dọn một kiểm thử tích hợp; `driver_events`, `audit_log`, `statement_versions` không bị đụng.

### P17-T02 · Xuất dữ liệu của một tài xế

- Lệnh cho Quản trị tạo việc `DRIVER_DATA_ZIP`: hồ sơ, chuyến đã chạy, vị trí, đồng ý; ghi `PERSONAL_DATA_EXPORTED`.

### P17-T03 · Dữ liệu một năm và hiệu năng truy vấn

- `ops/seed --days=365`: 250 chuyến/ngày, vị trí theo tuyến thật (tab 9 § Dữ liệu giả lập).
- `EXPLAIN ANALYZE` mọi truy vấn màn hình chính (danh sách đơn, dispatch-board, fleet-map, bảng kê, báo cáo); thêm chỉ mục bằng migration mới nếu cần.

### P17-T04 · Kiểm thử tải k6

- Kịch bản: 60 tài xế gửi sự kiện, 15 người dùng web, 30 xe gửi vị trí mỗi 15 giây, trong 1 giờ, trên máy giống mức A. Đạt khi p95 API < 300 ms, không lỗi; ghi kết quả vào tab 8 hoặc runbook.

### P17-T05 · Rà soát đủ kiểm thử bắt buộc

- 10 luồng Playwright ở tab 9 đều có và xanh (luồng nào thiếu thì bổ sung).
- `EndpointPermissionIT` phủ mọi endpoint trong `openapi.yaml` × 5 vai trò; ma trận 5 × 32 và bốn ca ADR-21 xanh.
- Mọi BR-01…BR-30 có ít nhất một ca đúng và một ca vi phạm: chạy lệnh dò tên kiểm thử theo mã BR và đối chiếu với tab 2.
- Semgrep, Trivy không còn cảnh báo High (riêng ảnh `tms-postgres` chỉ tính lỗ hổng đã có bản vá, Đ-33).

### P17-T06 · Khôi phục thử, tài liệu, phát hành

- Khôi phục thử từ pgBackRest trên máy tạm, ghi thời gian thực tế (RTO ≤ 4 giờ).
- Tài liệu: `api/openapi.yaml` kèm mô tả, `docs/runbooks/` (triển khai, khôi phục, xử lý sự cố bảo mật theo tab 7), hướng dẫn sử dụng tiếng Việt cho từng vai trò, cập nhật mọi tab bị ảnh hưởng.
- Phát hành cho toàn bộ tài xế theo quy trình `deploy-prod`.

- (Để lại từ P08) Việc dọn hằng ngày phải xoá dòng `shared.export_jobs` quá 7 ngày (Đ-09); file S3 đã tự hết hạn theo vòng đời.

## Tiêu chí ra phase (cũng là tiêu chí M6)

- [ ] Đủ 40 chức năng đạt Definition of Done ở tab 9 và tiêu chí nghiệm thu đã duyệt ở M1.
- [ ] k6 đạt; khôi phục thử đạt; việc dọn chạy và có cảnh báo.
- [ ] Tài liệu trong `docs/` khớp mã (chạy `spec-reviewer` trên toàn repo).
