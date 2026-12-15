# Kế hoạch triển khai mã nguồn – giai đoạn 1

Lập ngày 2026-11-28 từ bộ đặc tả trong `docs/` (tab 00…11, đính chính Đ-01…Đ-29, ADR-01…ADR-24, báo cáo công nghệ). Người thực hiện chính là AI agent (Claude Code); chủ dự án đọc lại và duyệt từng pull request.

## Plan này là gì, không là gì

- **Plan chỉ sắp thứ tự và chia nhỏ việc.** Nó không định nghĩa nghiệp vụ, bảng, API hay quyền. Mọi chi tiết đó nằm trong `docs/`, và plan chỉ trỏ tới đúng mục cần đọc.
- **Khi plan và `docs/` vênh nhau, `docs/` đúng.** Agent dừng lại, báo chỗ vênh, và sửa plan (không sửa mã cho khớp plan).
- **Khi `docs/` không nói, agent không đoán.** Ghi câu hỏi vào mục "Điểm chặn" của phase, hỏi chủ dự án; nếu chủ dự án chốt thì sửa tab liên quan và thêm mục Đ-xx (hoặc ADR nếu là quyết định kỹ thuật) trong cùng PR.

Thứ tự ưu tiên nguồn: tab Markdown (`docs/00…11`) > `docs/dinh-chinh-dac-ta.md` (chỉ dùng cho DDL bảng phụ, dữ liệu khởi tạo, và lý do) > `docs/adr/` > `docs/bao-cao-cong-nghe.md` > plan này > bản PDF.

## Hai tầng kế hoạch

| Tầng | Ở đâu | Ai viết | Nội dung |
| --- | --- | --- | --- |
| 1. Plan phase (file này và `Pxx-*.md`) | `docs/plan/` | Lập sẵn | Mục tiêu, mục tài liệu phải đọc, danh sách task, kiểm thử bắt buộc, tiêu chí xong, điểm chặn |
| 2. Plan chi tiết của một phase | `docs/plan/chi-tiet/Pxx-*.md` | Agent viết **khi bắt đầu phase**, sau khi đã đọc tài liệu | Từng bước TDD: file cụ thể, mã kiểm thử, lệnh chạy, commit (skill `superpowers:writing-plans`) |

Plan chi tiết được viết muộn có chủ đích: lúc đó mã của phase trước đã có, phiên bản thư viện đã ghim, nên tên lớp và chữ ký hàm khớp thật thay vì đoán trước 18 tuần.

## Cách agent làm một phase

Gõ `/tms-phase P05` (skill ở `.claude/skills/tms-phase/`). Skill dẫn qua đủ các bước; tóm tắt:

1. Đọc `docs/plan/README.md` (bảng trạng thái), file phase, rồi **mọi mục trong "Đọc trước"** của phase đó. Tra cứu thêm bằng skill `tms-spec` hoặc subagent `spec-navigator`.
2. Kiểm tra phase phụ thuộc đã `XONG`, điểm chặn đã gỡ. Chưa gỡ thì hỏi chủ dự án, không làm vòng qua.
3. Viết plan chi tiết vào `docs/plan/chi-tiet/` bằng `superpowers:writing-plans`.
4. Làm từng task theo TDD (`superpowers:test-driven-development`): kiểm thử mang mã BR viết trước, chạy đỏ, viết mã, chạy xanh.
5. Trước khi commit một task: chạy subagent `spec-reviewer` trên diff và skill `tms-done-check`.
6. Mỗi task một nhánh, một PR (< ~400 dòng không tính mã sinh). Cập nhật cột trạng thái bên dưới.

## Các phase

Mỗi đợt ở tab 10 được chia thành 1–4 phase cho vừa sức một agent. Chức năng vẫn xong đúng đợt như tab 10, nên các mốc M2–M6 không đổi.

| Phase | Tên | Đợt | Mốc | Chức năng xong | Cần xong trước | Trạng thái |
| --- | --- | --- | --- | --- | --- | --- |
| [P00](P00-khung-repo.md) | Khung repo, build, CI kiểm tra PR | 0 | | – | – | XONG (2026-11-29; CI PR #8 xanh cả backend gồm `TmsApplicationIT`, frontend, security. Còn mở: compose cục bộ chưa chạy thử vì máy chưa có Docker; câu hỏi bucket file xuất chuyển sang P08) |
| [P01](P01-nen-tang-shared-audit.md) | Nền tảng `shared`, ranh giới phân hệ, outbox, cache, nhật ký thao tác | 0 | | PLT-04 (phần ghi) | P00 | XONG (2026-11-29) |
| [P02](P02-phan-quyen-casbin.md) | Phân quyền jCasbin, bốn đánh dấu, kiểm thử ma trận quyền | 0 | | PLT-04 (tra cứu) | P01 | XONG (2026-12-02; PR #16…#24 đã merge vào `master`, mã `34f8312`; CI PR #24 xanh: 278 kiểm thử đơn vị, 104 kiểm thử tích hợp) |
| [P03](P03-ha-tang-aws-cicd.md) | Hạ tầng AWS, triển khai, sao lưu, giám sát | 0 | M2 | – | P00 (chạy song song P01–P02) | CHẶN (mã T01…T07 đã viết, PR #25…#43 đã merge vào `master`; còn ba tiêu chí ra phase trên AWS: chủ dự án `apply`, triển khai và khôi phục thử theo `docs/runbooks/aws-first-apply.md`) |
| [P04](P04-identity-settings.md) | Đăng nhập, tài khoản, vai trò, cài đặt, đồng ý | 1 | | PLT-01, PLT-02, PLT-05, PLT-06 | P02 | XONG (2026-12-03; PR #52 nhánh `feat/P04-identity-settings`, CI xanh 316 unit tests + 243 IT gồm `AuthFlowIT`, `EndpointPermissionIT`, `SettingsCacheIT`, `OpenApiExportIT`, `api/openapi.yaml`, `oasdiff`, `frontend`, `security`, `terraform`, `containers`) |
| [P05](P05-danh-muc-doi-xe.md) | Danh mục và đội xe (máy chủ), dữ liệu giả lập ban đầu | 1 | | MDM-01…MDM-07 | P04 | XONG (2026-12-05; PR #53 nhánh `feat/P05-masterdata-fleet`, 335 unit tests + 525 IT xanh gồm `EndpointPermissionIT` 420/420, `OpenApiExportIT`, `api/openapi.yaml`, `oasdiff`; nhập Excel chờ file mẫu thật) |
| [P06](P06-frontend-nen-web-quan-tri.md) | Nền giao diện, web quản trị đợt 1 | 1 | | (giao diện của PLT-01/02/05, MDM) | P04, P05 (API) | XONG (2026-12-05; PR #54 nhánh `feat/P06-frontend-admin`, `@tms/{api-client,domain,ui}`, `apps/admin` đủ màn hình PLT-01/02/04/05 & MDM-01..07, MapLibre `pmtiles://`, 14 Vitest tests + khung Playwright; còn mục chủ dự án duyệt chữ trên `staging`) |
| [P07](P07-pwa-tai-xe-dong-bo-ca.md) | Vỏ PWA tài xế, bộ đồng bộ, ca làm việc, lõi `execution` | 1 | | DRV-01 | P04, P06-T01/T02 | XONG (2026-12-05; nhánh `feat/P07-driver-pwa-execution`, đủ P07-T01..T06: `execution` bảng lõi + phân vùng tháng `event_locations` + `consent_lookup`, `POST /driver/events:batch` + `GET /driver/bootstrap` + `POST /driver/client-logs`, BR-15/17/27/28 + jqwik, cảnh báo CloudWatch `REJECTED > 1%`, `apps/driver` PWA + Dexie 6 bảng + SyncEngine Web Locks + `locationService`; PR #55 merge vào `master` 2026-12-05) |
| [P08](P08-don-hang.md) | Đơn hàng | 2 | | ORD-01…ORD-05 | P05, P06 | ĐANG LÀM (mã T01…T08 xong, PR #64 đã merge vào `master` ngày 2026-12-07; Playwright luồng 1 `e2e/orders.spec.ts` xanh trên CI (job `e2e`, PR #87); còn: ghim điểm trên bản đồ trong biểu mẫu đơn chưa làm, hiện chọn địa điểm trong danh mục hoặc nhập địa chỉ) |
| [P09](P09-chuyen-tai-xe-thong-bao.md) | Lõi chuyến (`dispatch`), chuyến của tài xế, thông báo, giấy vận tải trên app | 2 | M3 | PLT-03, DRV-02 | P07, P08 | ĐANG LÀM (T01–T04b, T05–T06 CI xanh 2026-12-08; T00, T04c chờ chủ dự án; Playwright `driver-trips` xanh trên CI (job `e2e`, PR #87)) |
| [P10](P10-dieu-phoi.md) | Lập chuyến, gán xe có ràng buộc, màn hình điều phối, nhắc hạn giấy tờ | 3 | | DSP-01, DSP-02, DSP-03, FLM-01 | P09 | ĐANG LÀM (T01–T06 CI xanh, PR #66 merge vào `master` 2026-12-09; Playwright luồng 2, 10 xanh trên CI (job `e2e`, PR #87)) |
| [P11](P11-moc-gio-bang-chung.md) | Mốc giờ tại điểm, bằng chứng, dẫn đường | 3 | M4 | DRV-03, DRV-04, DRV-05 | P09 (P10 cho luồng đầu cuối) | ĐANG LÀM (mã T01…T05 xong, PR #67 merge vào `master` 2026-12-09, CI xanh gồm `*IT` và `api/openapi.yaml`; còn: chụp 20 ảnh trên máy thật (<2 giây/ảnh), demo M4; Playwright luồng 3 `e2e/driver-trip-execution.spec.ts` xanh trên CI (job `e2e`, PR #87), xem ghi chú lỗi camera bên dưới) |
| [P12](P12-ban-do-sse-doi-xe.md) | Luồng SSE, bản đồ đội xe, đổi xe, xung đột đồng bộ | 4 | | TRK-01, DSP-04 | P10, P11 | ĐANG LÀM (mã T01…T05 xong, PR #68 merge vào `master` 2026-12-10, `*IT` xanh trên CI (gần nhất PR #85); Playwright luồng 5, 7 xanh trên CI (job `e2e`, PR #87); còn: SSE và PMTiles trên `staging`) |
| [P13](P13-ngoai-le-km-sos-mat-song.md) | Ngoại lệ, hàng còn trên xe, km, sự cố/SOS, mất sóng hoàn chỉnh | 4 | M5 | DRV-06, DRV-07, DRV-08, DRV-09 | P11, P12-T01 | ĐANG LÀM (mã T01…T06 xong, PR #69 merge vào `master` 2026-12-10, `*IT` xanh trên CI (gần nhất PR #85); Playwright luồng 3, 4, 6 xanh trên CI (job `e2e`, PR #87); còn: thử máy thật, demo M5) |
| [P14](P14-gsht-thue-ngoai-nhap-bu-chung-tu.md) | Thiết bị GSHT, xe thuê ngoài, nhập bù, chứng từ gốc | 5 | | TRK-02, DSP-05, DSP-06, DOC-01 | P13 | ĐANG LÀM (T01–T05 CI xanh, PR #70 merge vào `master` 2026-12-10; Playwright luồng 8 xanh trên CI (job `e2e`, PR #87); còn T06 thực địa) |
| [P15](P15-doi-soat-chot-ky.md) | Bảng kê, sửa số liệu, chốt kỳ có phiên bản | 6 | | RPT-01, RPT-02 | P14 | ĐANG LÀM (T01–T05 CI xanh, PR #71 merge vào `master` 2026-12-11; Playwright luồng 9 xanh trên CI (job `e2e`, PR #87); xem ghi chú chuyến thuê ngoài bên dưới) |
| [P16](P16-bao-cao-giay-van-tai-pdf.md) | Báo cáo vận hành, giấy vận tải PDF | 6 | | RPT-03 (+ PDF của DSP-01) | P15-T04 (thư viện PDF) | ĐANG LÀM (mã T01…T04 xong, PR #84 merge vào `master` 2026-12-13; còn: `EXPLAIN ANALYZE` trên dữ liệu 1 năm, đối chiếu NĐ 158/2024) |
| [P17](P17-hoan-thien.md) | Dọn dữ liệu, kiểm thử tải, đủ 10 luồng đầu cuối, khôi phục thử, tài liệu | 7 | M6 | (đủ 40) | P00…P16 | ĐANG LÀM (mã T01a/b/c, T02, T03, kịch bản T04, T05, tài liệu T06 xong, PR #85 merge vào `master` 2026-12-13, CI xanh 7/7; còn: dọn ảnh S3 (chờ chủ dự án quyết, Đ-45), chạy `EXPLAIN`/k6/khôi phục thử trên stack thật (chờ P03); đủ 10 luồng Playwright xanh trên CI (job `e2e`, PR #87), chưa chạy trên `staging`, phát hành prod) |

### Các phase sau khảo sát khách hàng (P18…P26)

Lập ngày 2026-12-14 từ câu trả lời khảo sát (bản scan 68 câu) và báo cáo `docs/danh-gia/2026-12-14-doi-chieu-khao-sat-khach-hang.md`. **Không gồm tính cước** (câu 44, 60): chủ dự án tạm gác. Các chức năng kéo lên từ giai đoạn 2/3 chỉ được viết mã sau khi P18 đã đưa chúng vào tab và Đ-xx/ADR.

| Phase | Tên | Chức năng | Cần xong trước | Trước phát hành? | Trạng thái |
| --- | --- | --- | --- | --- | --- |
| [P18](P18-chot-yeu-cau-khao-sat.md) | Chốt yêu cầu với khách, sửa giả định, đặc tả chức năng kéo lên, ADR-27/28 | (tài liệu) | – | Có | XONG (2026-12-14; Đ-46…Đ-51, ADR-27/28 theo quyết định tạm, khách **chưa** xác nhận bằng văn bản: xem `docs/khao-sat/2026-12-quyet-dinh.md` § Khách chưa quyết) |
| [P19](P19-sua-nhanh-theo-van-hanh.md) | Sửa nhanh: WeChat, tài xế mặc định, tạo đơn tương tự, hạn chứng từ, ngày nghiệp vụ ca đêm, người bốc xếp, số khách/chuyến | ORD-01, DSP-02, DOC-01, RPT-03, DSP-06 | T01–T04: không; T05–T07: P18-T05 | Có (T01–T07) | XONG (2026-12-14, PR #90; T05 cắt ngày lúc 04:00 là tạm quyết, khách chưa xác nhận) |
| [P20](P20-vietmap-web-push-that.md) | Adapter thật: Vietmap tìm địa chỉ và GSHT, Web Push; thử đúng máy tài xế | TRK-02, MDM-06, PLT-03 | P03 (`staging`), đầu mối Vietmap | Có | ĐANG LÀM (mã không bị chặn: chọn adapter, Web Push, tìm địa chỉ Vietmap, quãng đường nhà cung cấp; còn: khoá Vietmap và 50 địa chỉ để chốt ADR-15, API GSHT (ADR-08), thử máy thật, `staging`) |
| [P21](P21-don-dinh-ky-tuyen-co-dinh.md) | Đơn định kỳ cho tuyến cố định (60% chuyến) | ORD-06 | P18-T05, P19-T03 | Sau phát hành | XONG phần mã (2026-12-15, PR #92, CI xanh gồm Playwright); còn mở: bảng điều phối chưa đánh dấu đơn định kỳ, nhập tuyến thật trên `staging` (chờ P03) |
| [P22](P22-thong-bao-khach-duong-dan-theo-doi.md) | Đường dẫn theo dõi đơn, email, nút sao chép cho Zalo/WeChat, Zalo ZNS | (GĐ2 kéo lên) | P18-T04/T05, P20-T01, P03 | Sau phát hành | ĐÃ CÓ MÃ (PR A–D: bản chiếu, trang theo dõi, email, cấu hình và sao chép); T04 Zalo ZNS CHẶN chờ Zalo OA |
| [P23](P23-ung-dung-tai-xe-tren-kho-ung-dung.md) | Vỏ native: Android TWA, iOS Capacitor, APNs, phát hành lên kho | DRV-01, PLT-03 | ADR-27, P20-T03, P03 | Sau phát hành (ADR-27) | ĐANG LÀM (2026-12-15): T03 máy chủ APNs, lớp `platform`, T01 cấu hình TWA + Caddy + job CI, T04 runbook và bản nháp chính sách đã viết; còn T02 iOS (chờ 3 quyết định ở plan chi tiết và máy macOS), thử tay trên máy, tài khoản kho |
| [P24](P24-vai-tro-pham-vi-du-lieu.md) | Người → vai trò, giới hạn chi nhánh cho đơn/chuyến, phạm vi theo khách | PLT-02 | P18-T01/T05 | T01 có; T02 hoãn, T03 bỏ (Đ-46) | ĐANG LÀM (2026-12-16): mã xong T01 là tài liệu (`docs/huong-dan/nguoi-vai-tro.md`); chờ tên người và thử trên staging, khách xác nhận bằng văn bản  |
| [P25](P25-thu-hoi-pallet-xuat-misa.md) | Thu hồi vỏ pallet (Gaoqi), xuất bảng kê theo mẫu nhập Misa AMIS | MDM-09 (một phần), RPT-01 | P18-T05, file mẫu AMIS | Sau phát hành (trừ khi Gaoqi là khách 70%) | ĐANG LÀM (2026-12-16): T01 mã xong ở nhánh `feat/MDM-09-pallet-return`, chờ PR và CI; T02 chờ file mẫu AMIS  |
| [P26](P26-van-hanh-ca-dem-ha-tang.md) | Báo cáo giờ ca, trực đêm SOS, giờ bảo trì 03:00–06:00, hạ tầng theo quy mô 7 xe, nơi đặt dữ liệu, Đ-45 | DRV-01, DRV-08, RPT-03 | P18-T01, P03 | T02–T04 có | ĐANG LÀM (2026-12-16): mã xong T01 (`feat/DRV-01-shift-hours-report`), T03 (`chore/P26-ops`), T04 bước 14 (`feat/P26-photo-retention`), T02 hướng dẫn; chờ staging cho thử SOS, k6 và chi phí, chờ HCNS đối chiếu giờ ca  |

```mermaid
flowchart LR
  P18 --> P19
  P18 --> P21
  P18 --> P22
  P18 --> P23
  P18 --> P24
  P18 --> P25
  P18 --> P26
  P19 --> P21
  P03 --> P20
  P20 --> P22
  P20 --> P23
  P03 --> P22
  P03 --> P26
```

Thứ tự đề xuất:

1. Làm ngay: P19-T01…T04.
2. Tiếp theo (đặc tả đã có): P18-T02…T05, rồi P19-T05…T07, P24-T01, P26-T02.
3. Khi có P03 và đầu mối Vietmap: P20, P26-T03/T04. **Phát hành** khi P19, P20, P24-T01, P26-T02…T04 xong cùng các tiêu chí còn mở của P17 (thêm P25-T01 nếu Gaoqi là khách 70%).
4. Sau phát hành theo giá trị: P21 (đơn định kỳ), P22 (theo dõi và thông báo), P25 (pallet, AMIS), P26-T01, rồi P23 (ADR-27). P24-T02 hoãn, P24-T03 bỏ (Đ-46).

### Quy mô P19…P26

Số task theo file phase (mỗi task khoảng một PR). Chưa gắn ngày công: chưa có số đo tốc độ làm và duyệt để ước lượng; thời gian chờ bên ngoài mới quyết định lịch.

| Phase | Task | Chờ bên ngoài |
| --- | --- | --- |
| P19 | 7 (T08 bỏ) | – |
| P20 | 4 | Đầu mối Vietmap, `staging` (P03), máy tài xế |
| P21 | 3 | – (nghiệm thu cần danh sách tuyến) |
| P22 | 5 | AWS, tên miền, SES ra khỏi sandbox; Zalo OA |
| P23 | 4 | Tài khoản Google, Apple; duyệt kho |
| P24 | 1 (còn T01) | Tên người giữ vai trò |
| P25 | 2 | File mẫu AMIS |
| P26 | 4 | Người trực đêm; AWS (P03); khách đồng ý nơi đặt dữ liệu |

### Ghi chú lỗi ứng dụng thấy khi chạy Playwright trên CI (2026-12-13, chưa sửa)

- **Camera app tài xế đôi khi trống** (DRV-04): ở 3 lần chạy, khung `video` không có hình sau 5 giây (luồng 3). Nghi do `apps/driver/src/media/PhotoField.tsx` gán `srcObject` trong `requestAnimationFrame`, có thể chạy trước khi thẻ `video` được vẽ; **chưa kiểm chứng**. Spec đóng rồi mở lại camera (tối đa 3 lần) và ghi `srcObject` ra log; bỏ vòng này khi đã sửa.
- **Chuyến không có giờ dự kiến không hiện ở "Sửa số liệu"** (RPT-02, DSP-05): danh sách chuyến hoàn thành lọc theo `planned_start_at`, nên chuyến thuê ngoài tạo không kèm giờ thì không sửa được từ giao diện. Spec `settlement` điền giờ dự kiến.

Trạng thái dùng: `TODO`, `ĐANG LÀM (task Pxx-Tyy)`, `CHẶN (lý do)`, `XONG (ngày)`. Agent cập nhật cột này trong PR của task cuối mỗi phase.

```mermaid
flowchart LR
  P00 --> P01 --> P02 --> P04
  P00 --> P03
  P04 --> P05 --> P06
  P04 --> P07
  P06 --> P07
  P05 --> P08
  P06 --> P08
  P07 --> P09
  P08 --> P09
  P09 --> P10
  P09 --> P11
  P10 --> P12
  P11 --> P12
  P11 --> P13
  P12 --> P13
  P13 --> P14 --> P15 --> P16 --> P17
  P03 --> P17
```

## Một chỗ khác thứ tự với tab 10

Tab 10 đặt DRV-02 (chuyến của tài xế) ở Đợt 2 nhưng DSP-01 (lập chuyến) ở Đợt 3. DRV-02 đọc chuyến qua `DispatchApi` (báo cáo công nghệ § 4.5), nên P09 dựng trước **lõi** của `dispatch`: bảng `trips`, `stops`, `stop_tasks`, máy trạng thái chuyến, và use case tạo/gửi chuyến tối thiểu (chưa kiểm ràng buộc gán) để có dữ liệu cho tài xế. Màn hình lập chuyến, kiểm BR-07/08/09 và việc cần xử lý vẫn ở P10 (Đợt 3). Chức năng DSP-01 chỉ tính là xong ở P10.

## Quy ước task

- Mã task: `Pxx-Tyy`. Nhánh: `feat/<mã chức năng>-<mô tả ngắn>` (vd. `feat/DSP-02-assign-checks`); task nền không có mã chức năng thì dùng mã phase: `chore/P01-outbox`.
- Commit: Conventional Commits có mã, vd. `feat(dispatch): DSP-02 chặn gán xe quá tải (BR-07)`.
- Mỗi task kết thúc bằng kiểm thử xanh và một PR có thể duyệt riêng. Task lớn hơn ~400 dòng thì agent tách tiếp trong plan chi tiết.
- Tên kiểm thử mang mã BR: `BR07_blocksOverCapacity`, `BR07_allowsWithinCapacity`.
- Thư viện mới: ghi lý do trong PR; hạ tầng mới: cần ADR mới (`docs/adr/README.md`).

## Truy vết quy tắc nghiệp vụ → phase

| BR | Phase | BR | Phase | BR | Phase |
| --- | --- | --- | --- | --- | --- |
| BR-01, BR-02 | P08 | BR-11 | P11 | BR-21 | P10 |
| BR-03 | P08 | BR-12 | P11 | BR-22 | P15 |
| BR-04, BR-05 | P08 | BR-13 | P13 | BR-23 | P15 (tính kỳ ở P05) |
| BR-06 | P08 (đơn trả), P13 (Đ-17) | BR-14 | P13 | BR-24, BR-25 | P15 |
| BR-07, BR-08, BR-09 | P10 (hàm hạng GPLX ở P05) | BR-15 | P07 | BR-26 | P12 |
| BR-10 | P11 | BR-16 | P12 | BR-27, BR-28 | P07 (đồng ý ở P04) |
| | | BR-17 | P07 | BR-29 | P09 (từ chối), P10 (cảnh báo chưa xem) |
| | | BR-18 | P14 | BR-30 | P01 |
| | | BR-19 | P09 | BR-20 | P14 |
| BR-31, BR-32 | P21 | BR-33 | P25 | | |

## Điểm cần chủ dự án quyết hoặc làm (tổng hợp)

| Điểm | Chặn phase | Nguồn |
| --- | --- | --- |
| ~~Nhánh chính `master` hay `main`~~: đã chốt giữ `master` (2026-11-28) | – | Đ-30 |
| ~~Ảnh `redis` hay `valkey`~~: đã chốt `redis:8` (2026-11-28) | – | Đ-30 |
| ~~MinIO hết ảnh Docker~~: đã chốt RustFS cho môi trường cục bộ (2026-11-28) | – | Đ-30 |
| ~~File xuất lưu ở bucket nào~~: đã chốt bucket `…-proofs`, tiền tố `exports/`, xoá sau 7 ngày (2026-12-07) | – | Đ-35 |
| Giới hạn chi nhánh cho đơn (và chuyến), **hoãn** vì khách có 1 bãi (Đ-46): tab 7 yêu cầu lọc theo chi nhánh được gán, nhưng `order` không được gọi `identity` (tab 1). Hiện mọi người có `order.read` thấy đơn của mọi chi nhánh | trước khi bật giới hạn chi nhánh; P09, P10 | tab 7 § Quyền, tab 1 bảng phụ thuộc |
| ~~jCasbin `jdbc-adapter` có đặt được schema `identity` và tắt tự tạo bảng không~~: đã thử ở P02-T01, không ghi được cùng giao dịch nên dùng adapter tự viết (2026-12-01) | – | ADR-25, Đ-32 |
| Thư viện Web Push (ADR-16) | P09 (thử ở P09-T00, dời từ P01 ngày 2026-11-29) | ADR-16 |
| Tài khoản AWS của khách, tên miền, GitHub OIDC; agent không tự `terraform apply` | P03 | tab 8 |
| ~~Trivy chặn ảnh `tms-postgres`~~: đã chốt riêng ảnh này chỉ chặn lỗ hổng đã có bản vá (2026-12-02) | – | tab 7, Đ-33 |
| ~~Cảnh báo khi bản sao lưu full/differential thất bại~~: đã thêm (2026-12-03, theo đề xuất của phiên điều phối; chủ dự án đổi được) | – | tab 8, Đ-33 |
| ~~`/actuator/health` công khai chưa giới hạn tần suất~~: tạm chấp nhận rủi ro, kết quả đệm 10 giây, không thêm plugin Caddy (2026-12-03, theo đề xuất của phiên điều phối; chủ dự án đổi được) | – | tab 7, Đ-33 |
| Nhà cung cấp tìm địa chỉ (ADR-15) | P05-T04 (adapter thật) | ADR-15 |
| Dữ liệu `license_class_rules` phải đối chiếu Luật 36/2024/QH15 trước khi phát hành | P05-T07, P10 | Đ-14 |
| Định dạng file Excel của khách để nhập dữ liệu ban đầu | P05-T08 | tab 10 Đợt 1 |
| File PMTiles Việt Nam và bucket tĩnh | P06-T05, P12 | tab 6 § Nền bản đồ |
| Kết quả thử thiết bị (M2): danh sách máy hỗ trợ | P07 | tab 5 § Thử trên thiết bị |
| Trường bắt buộc của giấy vận tải (NĐ 158/2024, sửa bởi NĐ 218/2026) | P09-T05, P16 | Đ-18 |
| API thiết bị GSHT (ADR-08, M2) | P14-T01 (adapter thật) | ADR-08 |
| Mẫu bảng kê khách duyệt (M3) | P15-T04 | tab 10 |
| ~~Thư viện PDF (ADR-17)~~: đã chốt openhtmltopdf (2026-12-10) | – | ADR-17 |
| Công thức chỉ số vận hành, tiêu chí nghiệm thu từng chức năng (M1) | P16, mọi phase | tab 2 § Chỉ số, tab 10 |
| ~~Câu trả lời khảo sát (0/68)~~: khách đã trả lời (bản scan, 2026-12); đối chiếu ở `docs/danh-gia/2026-12-14-doi-chieu-khao-sat-khach-hang.md`, câu còn mở chuyển sang P18-T01 | P18…P26 | báo cáo khảo sát |
| ~~Ứng dụng tài xế trên kho ứng dụng~~: phát hành PWA trước, lên kho sau (tạm, 2026-12-14) | – | ADR-27 |
| ~~Kênh thông báo ra ngoài~~: email, Zalo ZNS khi có OA, không WeChat (tạm) | – | ADR-28, Đ-47 |
| ~~Ngày của chuyến ca đêm~~: ngày bắt đầu ca, cắt 04:00 (tạm). Còn thiếu tên người trực SOS | P26-T02 | Đ-48 |
| Nơi đặt dữ liệu: thiết kế theo AWS Singapore; **chờ khách đồng ý bằng văn bản** trước khi đưa dữ liệu thật | P03, P26-T04 | khảo sát câu 63 |
| Tính cước: tạm gác theo quyết định chủ dự án (2026-12-14) | – | khảo sát câu 44, 60 |
| Cách xoá ảnh S3 quá hạn khi khách có hạn lưu riêng (`execution` không đọc được `masterdata`) | P26-T04 (đã chốt cách làm ở Đ-51) | Đ-45, Đ-51 |

Thiếu một điểm chặn thì agent vẫn làm được phần không phụ thuộc (interface, bản giả lập, kiểm thử) và đánh dấu task còn lại `CHẶN`.
