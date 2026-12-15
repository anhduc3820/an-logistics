# P26 · Ca làm việc, trực đêm, bảo trì, hạ tầng theo quy mô thật: plan chi tiết

> Lập 2026-12-15, **chưa duyệt**. Thứ tự theo quyết định 2026-12-14: T02, T03, T04 trước phát hành; T01 sau phát hành. Phần lớn là tài liệu, cấu hình và hạ tầng; chỉ T01 có mã ứng dụng. Việc cần AWS (`staging`) hoặc khách bị chặn ghi rõ từng bước.

**Goal:** vận hành ca đêm an toàn (SOS có người nhận), giờ bảo trì và sao lưu không đụng giờ làm việc, hạ tầng và hạn lưu dữ liệu khớp quy mô 7 xe, HCNS có số giờ ca để tự tính tăng ca.

**Architecture:** không đổi kiến trúc. T01 thêm một trang báo cáo trong `reporting` đọc qua view `reporting.*` có sẵn. T03 sửa hẹn giờ systemd và `deploy.sh`. T04 thuộc tài liệu, và dọn ảnh S3 theo Đ-51 (hiện thực tách PR).

**Global Constraints:** không `terraform apply`; không đặt khoá bí mật; không đưa dữ liệu thật lên khi khách chưa đồng ý nơi đặt dữ liệu; không tính lương; đổi cỡ máy cần Đ-xx, đổi nhà cung cấp cần ADR thay ADR-10.

## Căn cứ

| Việc | Nguồn |
| --- | --- |
| Giờ ca, `shift.types`, ngày nghiệp vụ | `docs/dinh-chinh-dac-ta.md:1922` (Đ-48 điểm 1, 6); `business_day.cutoff_time` |
| Ca tự mở/đóng | BR-27, `docs/02-nghiep-vu.md:174`; `execution/domain/ShiftPolicy.java`, `execution/application/AutoCloseIdleShiftsJob.java` |
| SOS và leo thang | `docs/06-tich-hop-ben-ngoai.md:70` (Đ-19); `settings/SettingKey.java:64-68` (`sos.oncall_user_ids`, `sos.hotline`, `sos.escalate_after_min`); `dispatch/application/SosEscalationJob.java` |
| Sao lưu 02:00 | `docs/08-ha-tang-van-hanh.md:126`; `infra/systemd/tms-backup-full.timer`, `tms-backup-diff.timer`; `infra/tests/backup.test.sh:93-94`; Đ-33 |
| Khung triển khai | `infra/bin/deploy.sh:60-68` (khoá sao lưu), `docs/runbooks/deploy.md` |
| Hạn lưu ảnh | Đ-45 (điểm còn mở), Đ-51; `docs/03-co-so-du-lieu.md:381`; `retention.photo_months` |
| Nơi đặt dữ liệu, quyết định tạm | `docs/khao-sat/2026-12-quyet-dinh.md` dòng 8a, 8b; ADR-10; `docs/runbooks/aws-first-apply.md` |

## T02 · Trực đêm và SOS (nhánh `chore/P26-ops`)

- [ ] 1. Soạn `docs/huong-dan/truc-dem.md` cho người trực: bật thông báo trên điện thoại, SOS gồm gì, xử lý thế nào, khi nào gọi `sos.hotline`, leo thang sau `sos.escalate_after_min` (mặc định 5) tới người có quyền `sos.escalation` (Ban giám đốc). Không số điện thoại trong repo.
- [ ] 2. Thêm vào `docs/huong-dan/quan-tri.md` § Cài đặt: cách đặt `sos.oncall_user_ids` (đổi người trực luân phiên), `sos.hotline` (số do khách cấp); lưu ý đổi bằng màn Cài đặt, ghi `audit_log`.
- [ ] 3. Kiểm thử mã đã có (không đổi mã): chạy `SosEscalationJob` test hiện có để xác nhận ba ca: có người trực nhận; không ai nhận → leo thang; danh sách trực rỗng → chỉ người có `workitem.handle`. Nếu thiếu ca nào, viết test đỏ trước (`rg "SosEscalation" backend/src/test`). Danh sách trực rỗng và không hotline: ứng dụng tài xế phải ẩn nút gọi, không hiện số rỗng (kiểm `apps/driver`).
- [ ] 4. **Chặn (cần `staging` và người trực thật):** thử SOS 23:00, kiểm người trực nhận push và leo thang đúng hạn. Ghi kết quả vào runbook.
- [ ] 5. Nếu khách không có ai trực: ghi rủi ro vào biên bản; nút gọi hotline là đường chính.

## T03 · Giờ bảo trì và lịch sao lưu (nhánh `chore/P26-ops`)

- [ ] 6. Đ-xx mới (số kế tiếp trong `docs/dinh-chinh-dac-ta.md`, thêm dòng vào bảng đầu file): khung bảo trì 03:00–06:00; sao lưu full chủ nhật và differential các ngày khác dời 02:00 → 03:00 (ca đêm kết thúc 02:00). Việc dọn dữ liệu đang chạy 03:00 (Đ-45 điểm 3): kiểm trùng giờ với sao lưu; nếu trùng, dời sao lưu 03:30 hoặc dọn 04:00, chọn trong Đ-xx kèm lý do.
- [ ] 7. Kiểm thử đỏ trước: sửa `infra/tests/backup.test.sh:93-94` sang giờ mới, chạy `bash infra/tests/backup.test.sh` thấy đỏ.
- [ ] 8. Sửa `infra/systemd/tms-backup-full.timer`, `tms-backup-diff.timer` (mô tả và `OnCalendar`), chạy lại thấy xanh. Snapshot DLM 01:00 giữ nguyên (không đụng Terraform; nếu muốn dời, đó là việc Terraform riêng, chưa `apply`).
- [ ] 9. `infra/bin/deploy.sh`: in cảnh báo nếu chạy ngoài 03:00–06:00 giờ Việt Nam, **không chặn** (sửa lỗi gấp vẫn chạy được; cho phép đặt `TMS_DEPLOY_OUTSIDE_WINDOW_OK=1` để tắt cảnh báo); thay chú thích dòng 61 "trùm lên 02:00". Thêm kiểm thử vào `infra/tests/` cùng kiểu các kiểm thử sh hiện có (xem `ls infra/tests`).
- [ ] 10. Cập nhật tab 8 (bảng sao lưu dòng 126, mục triển khai, thêm khung bảo trì), `docs/runbooks/deploy.md`, `docs/runbooks/restore.md` nếu nhắc 02:00 (`rg "02:00" docs infra`).
- [ ] 11. Soạn đoạn nói với khách: RPO 15 phút, RTO 4 giờ, ứng dụng tài xế vẫn lưu thao tác khi máy chủ ngừng; RTO ngắn hơn trong 8h–21h cần ADR mới (máy dự phòng) và chi phí. Đặt trong `docs/khao-sat/` hoặc `docs/huong-dan/ban-giam-doc.md`, chờ chủ dự án gửi.

## T04 · Hạ tầng theo quy mô và quyết định dữ liệu

- [ ] 12. Tính lại chi phí tháng ở tab 8 cho 7 xe (t4g.small có đủ không) dựa trên số đo thật; **bị chặn** bởi k6 trên `staging` (P03, `docs/runbooks/kiem-thu-tai.md`). Trước đó chỉ ghi giả định và ghi "chưa đo". Đổi cỡ máy: Đ-xx, sửa biến Terraform nhưng không `apply`.
- [ ] 13. Nơi đặt dữ liệu: giữ Singapore theo quyết định tạm; **chặn** chờ khách đồng ý bằng văn bản. Nếu khách bắt buộc trong nước: ADR mới thay ADR-10 (không sửa ADR-10, chỉ thêm `> Thay bởi`), đánh giá lại P03.
- [ ] 14. Hạn lưu ảnh (Đ-51, PR riêng, có mã): `FileStorage` thêm thao tác xoá (adapter S3 + bản giả); `dispatch.stop_tasks.photo_retention_months` chép từ khách lúc gửi chuyến (migration, chép như bước P25-T01 PR A); `DispatchApi` thêm truy vấn hạn theo việc; job dọn của `execution` xoá **đối tượng S3** quá hạn, giữ dòng `execution.proofs`. Test đỏ trước: `ảnh quá hạn bị xoá`, `ảnh có hạn riêng dài hơn được giữ`, `S3 lỗi thì thử lại lần sau, không xoá dòng`; IT với RustFS. Đóng mục "Còn mở" của Đ-45 bằng Đ-xx, đổi Đ-51 sang đã hiện thực. Đây cũng là phần dọn ảnh còn treo ở P17-T01.

## T01 · Báo cáo giờ ca theo tài xế (sau phát hành, nhánh `feat/DRV-01-shift-hours-report`)

Phụ thuộc: khoá `shift.types` chưa có trong `SettingKey` (xác nhận `rg shift.types backend/src/main`).

- [ ] 15. Đăng ký khoá `shift.types` (JSON danh sách `{code,start,end,breakMinutes}`, mặc định theo Đ-48 điểm 6, kiểm tra giá trị: giờ hợp lệ, `breakMinutes ≥ 0`) trong `SettingKey` và `R__zz_settings_defaults.sql` (theo mẫu khoá `business_day.cutoff_time`, `V202612141200`); test đọc/ghi và từ chối giá trị sai.
- [ ] 16. Kiểm thử đỏ: `ca đêm 17:00–02:00 qua nửa đêm tính một ca, đúng ngày nghiệp vụ` (hàm ngày nghiệp vụ của P19-T05), `ca tự đóng BR-27 vẫn có giờ đóng`, `giờ vượt chuẩn = giờ làm − chuẩn ca − nghỉ`, `ca không khớp kiểu nào xếp theo giờ mở gần nhất`.
- [ ] 17. `reporting`: use case `ShiftHoursReportUseCase` (marker `@RequiresPermission` của báo cáo vận hành hiện có, không thêm mã quyền), đọc `reporting.v_*` ca (nếu chưa có view: migration `reporting` mới, không JOIN xuyên schema ngoài view); endpoint `GET /api/v1/reports/shift-hours` với `@UseCaseEndpoint`, xuất Excel qua `ExportReportUseCase`/`ReportExcelWriter`.
- [ ] 18. Trang "Giờ ca theo tài xế" trong admin (`vi.ts`, định dạng giờ `dd/MM/yyyy HH:mm`, số kiểu Việt Nam), test Vitest.
- [ ] 19. `openapi.yaml`, `gen:api`, cập nhật tab 4/2 và Đ-48 điểm 6 đã hiện thực; ma trận quyền 5 × 32 không đổi.
- [ ] 20. **Chặn nghiệm thu:** HCNS đối chiếu một tháng với bảng chấm công thật.

## Lệch so với đặc tả

- File phase nói sao lưu dời "sang 03:00"; Đ-45 điểm 3 đã đặt việc dọn dữ liệu lúc 03:00, nên phải chọn giờ không trùng ở bước 6 (ghi trong Đ-xx).
- Khung 03:00–06:00 nằm trong lúc việc dọn và sao lưu chạy; `deploy.sh` đã giữ khoá sao lưu nên triển khai tự chờ, không cần đổi.

## Tiêu chí ra phase

- [ ] HCNS xuất được giờ ca một tháng thử và khớp bảng chấm công (T01, chờ khách).
- [ ] Thử SOS ban đêm trên `staging` đạt (chờ P03, người trực).
- [ ] Tab 8 có khung bảo trì, lịch sao lưu mới, chi phí theo quy mô thật; Đ-45 đóng (một phần làm được ngay: bước 6–10, 14; chi phí chờ k6).
