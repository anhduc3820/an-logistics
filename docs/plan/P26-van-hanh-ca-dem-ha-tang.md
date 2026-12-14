# P26 · Ca làm việc, trực đêm, bảo trì và hạ tầng theo quy mô thật

> Sau khảo sát · Chức năng: DRV-01 (ca), DRV-08 (SOS), RPT-03 · Vận hành, tab 8 · Cần xong trước: P18-T01 (giờ ca, người trực, nơi đặt dữ liệu, hạn lưu ảnh); P03 cho T03/T04 · Nhánh gợi ý: `feat/DRV-01-shift-hours-report`, `chore/P26-ops`

> **Cập nhật 2026-12-14 (ưu tiên hơn nội dung bên dưới nếu vênh):** Đ-48 (khoá `shift.types`, ngày nghiệp vụ), Đ-51 (hạn lưu ảnh: 24 tháng, hạn riêng chép vào `StopTask`). Trực đêm: người trực luân phiên. Nơi đặt dữ liệu: tạm Singapore, chờ khách đồng ý bằng văn bản. T01 làm sau phát hành.

## Mục tiêu

Khách có ca ngày 8h–20h và ca đêm 17h–2h, tính tăng ca khi quá giờ (câu 51); chỉ một điều phối viên làm từ 8h (câu 20); giờ ảnh hưởng nhất khi hệ thống ngừng là 8h–21h (câu 66); chỉ có 7 xe (câu 2); chưa đồng ý nơi đặt dữ liệu và hạn lưu ảnh (câu 62, 63). Phase này làm cho vận hành thật an toàn ban đêm, và cho hạ tầng khớp quy mô và quyết định dữ liệu.

## Đọc trước (bắt buộc)

- `docs/02-nghiep-vu.md` BR-27 (ca tự mở/đóng), BR-28, § Chỉ số vận hành.
- `docs/06-tich-hop-ben-ngoai.md` § Thông báo đẩy (SOS, `sos.oncall_user_ids`, `sos.escalate_after_min`, Đ-19).
- `docs/08-ha-tang-van-hanh.md` toàn bộ (RPO/RTO, lịch sao lưu 02:00, triển khai, cảnh báo, chi phí).
- `docs/adr/ADR-10-mot-ec2-docker-compose-terraform.md`, ADR-11, ADR-20; `docs/runbooks/aws-first-apply.md`.
- `docs/dinh-chinh-dac-ta.md` Đ-33, Đ-45.

## Task

### P26-T01 · Báo cáo giờ ca theo tài xế (không tính lương)

- Khoá cài đặt kiểu ca (ví dụ `shift.types = [{code: DAY, start: "08:00", end: "20:00", break_min: 60}, {code: NIGHT, start: "17:00", end: "02:00", break_min: 60}]`), theo Đ-xx của P18. Ca hiện có (BR-27) được gắn kiểu ca theo giờ mở.
- Báo cáo RPT-03 thêm trang "Giờ ca theo tài xế": giờ mở, giờ đóng, số giờ, số giờ vượt chuẩn; xuất Excel để HCNS tự tính tăng ca. Ngày của ca theo hàm ngày nghiệp vụ của P19-T05.
- Không tính tiền tăng ca, không tính lương (giữ ngoài phạm vi).
- Kiểm thử: ca đêm qua nửa đêm tính đúng một ca và đúng ngày; ca tự đóng (BR-27) vẫn có giờ đóng.

### P26-T02 · Trực đêm và SOS

- Cấu hình `sos.oncall_user_ids`, `sos.hotline`, người có quyền `sos.escalation` theo biên bản; hướng dẫn trong `docs/huong-dan/` cho người trực (nhận thông báo trên điện thoại, xử lý việc cần xử lý ngoài giờ).
- Kiểm tra trên `staging`: SOS lúc 23h không có điều phối đăng nhập → người trực nhận thông báo; sau `sos.escalate_after_min` phút → leo thang.
- Nếu không có ai trực: ghi rõ rủi ro trong biên bản, và ứng dụng tài xế hiện nút gọi `sos.hotline` (đã có theo Đ-19) là đường chính.

### P26-T03 · Giờ bảo trì và sao lưu

- Ghi vào tab 8: khung triển khai và bảo trì 03:00–06:00 (sau khi ca đêm kết thúc lúc 2h, trước ca ngày); `deploy.sh` cảnh báo nếu chạy ngoài khung (không chặn sửa lỗi gấp).
- Xem lại lịch sao lưu full/differential 02:00 (Đ-33): dời sang 03:00 để không trùng phút cuối ca đêm; sửa hẹn giờ systemd và Đ-33.
- Nói rõ với khách RPO 15 phút, RTO 4 giờ và việc ứng dụng tài xế vẫn lưu thao tác khi máy chủ ngừng; nếu khách cần RTO ngắn hơn trong 8h–21h thì cần ADR mới (máy dự phòng), có chi phí.

### P26-T04 · Hạ tầng theo quy mô 7 xe và quyết định dữ liệu

- Tính lại chi phí tháng ở tab 8 và kế hoạch với quy mô thật (máy t4g.small có đủ không, thử bằng k6 với tải 20 chuyến/ngày × 10 sau P03); đổi cỡ máy cần Đ-xx, không cần ADR mới nếu vẫn là mức A.
- Nơi đặt dữ liệu: nếu khách đồng ý Singapore thì ghi biên bản và bỏ điểm chặn; nếu bắt buộc tại Việt Nam thì viết ADR thay thế ADR-10 (nhà cung cấp trong nước, vẫn Docker Compose + PostgreSQL), đánh giá lại P03.
- Hạn lưu ảnh: chốt Đ-45 theo câu trả lời của khách (hạn tối đa chung và hạn riêng theo khách), rồi làm phần dọn ảnh S3 còn treo ở P17-T01.

## Tiêu chí ra phase

- [ ] HCNS xuất được giờ ca một tháng thử và đối chiếu khớp bảng chấm công hiện có.
- [ ] Thử SOS ban đêm trên `staging` đạt.
- [ ] Tab 8 có khung bảo trì, lịch sao lưu mới, chi phí theo quy mô thật; Đ-45 đóng.

## Điểm chặn / câu hỏi

- Giờ ca chuẩn và việc có cần báo cáo tăng ca (P18-T01).
- Người trực đêm (P18-T01).
- Nơi đặt dữ liệu, hạn lưu ảnh (P18-T01); P03 cho mọi việc trên AWS.
