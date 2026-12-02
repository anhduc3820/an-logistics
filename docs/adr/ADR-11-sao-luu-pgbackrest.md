# ADR-11: Sao lưu bằng pgBackRest (WAL lên S3 ≤ 15 phút) và snapshot EBS

- **Ngày:** 2026-11-25
- **Trạng thái:** Thay thế một phần bởi ADR-26 (thời gian giữ WAL, snapshot trước triển khai); phần còn lại đã chốt
- **Thay thế:** –
- **Liên quan:** ADR-03, ADR-10, ADR-20 (Redis không cần sao lưu) · tab 8

## Bối cảnh

- Mục tiêu đã cam kết với khách: mất tối đa **15 phút** dữ liệu (RPO) và chạy lại trong **4 giờ** (RTO).
- Ở mức A, PostgreSQL tự chạy trên EC2 (ADR-10), nên không có point-in-time restore của RDS.
- Snapshot EBS hằng ngày chỉ đạt RPO 24 giờ.
- pgBackRest từng có giai đoạn thiếu người duy trì; dự án đã được tài trợ duy trì trở lại từ 05/2026.

## Quyết định

- **pgBackRest** trong cùng ảnh `tms-postgres`, kho trên S3 `…-backups` (versioning, mã hoá, người dùng IAM thường không có quyền xoá).
  - WAL đẩy lên S3 mỗi khi đầy một file hoặc tối đa 15 phút (`archive_timeout=900`), giữ 14 ngày.
    > Thay bởi ADR-26: WAL giữ theo 2 bản đầy đủ, cửa sổ khôi phục 7–14 ngày.
  - Bản đầy đủ chủ nhật 02:00, bản chênh lệch các ngày khác 02:00, giữ 2 bản đầy đủ gần nhất.
- **Snapshot EBS** bằng Data Lifecycle Manager 01:00 hằng ngày và trước mỗi lần triển khai, giữ 14 bản.
  > Thay bởi ADR-26: bản trước triển khai do quy trình triển khai tự chụp và dọn.
- Ảnh trên S3 dựa vào versioning của bucket (phiên bản cũ giữ 30 ngày).
- Redis không sao lưu: chỉ là cache, không lưu xuống đĩa (ADR-20).
- Quy trình dựng lại ghi trong `docs/runbooks/restore.md`: `terraform apply` → `bootstrap.sh` → `pgbackrest restore` → kiểm tra nhanh.

## Phương án đã xem xét

- **Chỉ snapshot EBS:** đơn giản nhất. Nhưng RPO 24 giờ, không đạt cam kết.
- **WAL-G:** tương đương về tính năng, viết bằng Go. Giữ làm phương án dự phòng nếu pgBackRest ngừng duy trì.
- **`pg_dump` hằng đêm:** dễ khôi phục từng bảng. Nhưng RPO 24 giờ; chậm khi dữ liệu lớn.
- **Barman:** cần một máy chủ sao lưu riêng.

## Hệ quả

- Cảnh báo nghiêm trọng khi quá 30 phút không có WAL mới trên S3 (tab 8).
- Khôi phục thử trên máy tạm trước khi vận hành chính thức và mỗi quý một lần; ghi thời gian thực tế vào báo cáo vận hành tháng. Script `ops/restore-check`.
- Lên mức B thì bỏ pgBackRest, dùng sao lưu tự động của RDS.

## Xem lại khi

- pgBackRest ngừng duy trì lần nữa: chuyển sang WAL-G.
- Lần khôi phục thử vượt 4 giờ.

## Lịch sử

- 2026-11-25: tạo trong bộ đặc tả, trạng thái Đề xuất.
- 2026-11-26: ghi rõ Redis không thuộc phạm vi sao lưu (ADR-20).
- 2026-11-27: chủ dự án chốt, trạng thái Đã chốt.
- 2026-12-02: thay một phần bởi ADR-26 (P03).
