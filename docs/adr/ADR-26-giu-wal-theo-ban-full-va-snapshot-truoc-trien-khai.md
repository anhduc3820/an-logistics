# ADR-26: Giữ WAL theo 2 bản full (cửa sổ 7–14 ngày); snapshot trước triển khai do quy trình triển khai tự chụp và dọn

- **Ngày:** 2026-12-02
- **Trạng thái:** Đã chốt (2026-12-02)
- **Thay thế:** một phần ADR-11: thời gian giữ WAL, và công cụ chụp snapshot trước triển khai
- **Liên quan:** ADR-11 · Đ-33 · NFR về RPO, RTO · tab 8

## Bối cảnh

Dựng P03 thấy hai chỗ ADR-11 không thực hiện đúng chữ được:

- pgBackRest hết hạn WAL theo **số bản sao lưu**, không theo số ngày. "Giữ 14 ngày WAL" cùng "giữ 2 bản full" (full hằng tuần) không thể cùng đúng chính xác.
- Data Lifecycle Manager chỉ tạo snapshot theo lịch, và chỉ xoá snapshot do chính nó tạo. Nó không chụp "trước mỗi lần triển khai" và không dọn được bản do quy trình triển khai chụp.

## Quyết định

- `repo1-retention-full=2`, `repo1-retention-archive-type=full`, `repo1-retention-archive=2`. Với full chủ nhật 02:00, cửa sổ khôi phục theo thời điểm là **7 đến 14 ngày**.
- Data Lifecycle Manager chụp hằng ngày 01:00 giờ Việt Nam, giữ 14 bản.
- `deploy-prod` chụp thêm một bản trước khi triển khai, gắn tag `Snapshot=pre-deploy`, và tự xoá bản cũ, giữ 14. Vai trò triển khai chỉ xoá được snapshot mang tag đó của đúng môi trường.

Phần còn lại của ADR-11 giữ nguyên: pgBackRest, WAL lên S3 tối đa 15 phút, lịch full và chênh lệch, RPO 15 phút, RTO 4 giờ.

## Phương án đã xem xét

- **Giữ 3 bản full:** cửa sổ 14 đến 21 ngày, đảm bảo đủ 14 ngày. Tốn thêm một bản full trên S3. Không chọn; đổi lại chỉ là sửa một số trong `pgbackrest.conf`.
- **Giữ WAL theo thời gian bằng vòng đời S3:** xoá WAL ngoài tầm kiểm soát của pgBackRest làm hỏng kho. Loại.
- **Chỉ dùng DLM cho cả hai loại snapshot:** không làm được, DLM không chụp theo yêu cầu.

## Hệ quả

- Cần khôi phục về thời điểm cũ hơn 7 ngày thì không chắc còn WAL; vẫn còn snapshot ổ đĩa (14 ngày).
- Mỗi bản full chạy tay (như bản đầu sau lần triển khai đầu) cũng tính vào 2 bản được giữ, nên đẩy bản cũ hết hạn sớm và cửa sổ tạm thời ngắn hơn 7 ngày.
- Bước dọn snapshot nằm trong `deploy-prod.yml`; nó hỏng thì snapshot tích lại, thấy ở chi phí.
- `infra/tests/postgres.test.sh` kiểm cấu hình pgBackRest đọc được; `infra/terraform/modules/tms-env/tests/` kiểm quyền xoá snapshot.

## Xem lại khi

- Khách yêu cầu khôi phục theo thời điểm dài hơn 7 ngày: tăng lên 3 bản full.

## Lịch sử

- 2026-12-02: tạo, trạng thái Đã chốt (chủ dự án duyệt cùng plan P03).
