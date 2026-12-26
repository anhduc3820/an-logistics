# Đính chính đặc tả – giai đoạn 1

Ngày: 2026-11-26 · Áp dụng cho: *Bộ tài liệu phát triển – Hệ thống Quản lý & Điều phối Vận tải* (PDF 91 trang, bản Nov 25, 2026)

File này ghi các chỗ vênh hoặc còn thiếu trong bộ tài liệu và cách đã chốt.

**Ngày 2026-11-26 đã xuất cả 11 tab ra Markdown (`docs/00-tong-quan.md` … `docs/11-adr.md`) và gộp mọi mục Đ-01…Đ-26 vào đúng tab (Đ-27 trở đi gộp ngay khi viết).** Từ nay các tab Markdown là nguồn chính; bản PDF chỉ còn để tham khảo. File này giữ vai trò nhật ký lý do sửa, và vẫn là nơi duy nhất chứa DDL các bảng phụ (Đ-05, Đ-13, Đ-14, Đ-17, Đ-18, Đ-19) cùng dữ liệu khởi tạo (vai trò, mã lý do, khoá cài đặt); tab 3 trỏ sang đây. Sửa một quyết định thì sửa tab, rồi thêm mục Đ-xx mới vào đây nếu cần ghi lý do.

Các mục cũ dẫn tới `docs/plan/`, `docs/khao-sat/`, `docs/danh-gia/` và `docs/superpowers/`: các thư mục này đã gỡ ngày 2026-12-22, chỉ còn trong lịch sử git.

Tất cả các mục, trừ phần "Tạm quyết" và "Còn mở" của Đ-60, đều ở trạng thái **Chốt**, dùng ngay khi lập trình. Có hai việc phải đối chiếu văn bản luật trước khi phát hành: dữ liệu khởi tạo bảng quy tắc hạng GPLX (Đ-14) và danh sách trường bắt buộc của giấy vận tải (Đ-18). Nếu khảo sát cho thấy cần thêm giá trị (loại ngoại lệ, loại giấy tờ, kiểu thùng, loại kỳ), mỗi lần thêm là một migration mới; cấu trúc bảng không đổi.

| # | Nội dung | Tab bị ảnh hưởng | Trạng thái |
|---|---|---|---|
| Đ-01 | Số phân hệ là 14, không phải 12 | 1, 9 | Chốt · đã gộp |
| Đ-02 | Kết quả `DUPLICATE` / `REJECTED` không lưu vào `driver_events` | 3, 4, 5 | Chốt · đã gộp |
| Đ-03 | Cột `proofs.capture_fallback`; mã lỗi 426 | 3, 4, 5 | Chốt · đã gộp |
| Đ-04 | `TRANSFERRED` là trạng thái trung gian; điểm dừng có thêm `TRANSFERRED` | 2, 3, 5 | Chốt · đã gộp |
| Đ-05 | Các bảng chưa có DDL (phần 1: bảng vận hành) | 3 | Chốt · đã gộp |
| Đ-06 | Số pallet: cảnh báo trong BR-09, không chặn trong BR-07 | 2, 4 | Chốt · đã gộp |
| Đ-07 | Sự kiện cho phân hệ `settlement` phải mang đủ dữ liệu | 1, 4 | Chốt · đã gộp |
| Đ-08 | Đổi tên `StopCompleted` → `StopTaskCompleted`; thêm 2 sự kiện | 1, 4 | Chốt · đã gộp |
| Đ-09 | Quyền DB cho việc tạo/xoá phân vùng và dọn bảng kỹ thuật | 3, 8 | Chốt · đã gộp |
| Đ-10 | Endpoint nhận log từ ứng dụng tài xế | 4, 5 | Chốt · đã gộp |
| Đ-11 | Ma trận quyền: đã đối chiếu, dữ liệu khởi tạo vai trò; phạm vi `audit.read.settlement` | 7 | Chốt · đã gộp |
| Đ-12 | Danh sách giá trị: loại ngoại lệ, nhóm lý do, tham số cài đặt | 2, 5 | Chốt · đã gộp |
| Đ-13 | DDL `shared`, `identity`, `settings`, `notification`; giới hạn gọi lưu trong PostgreSQL | 3, 7 | Chốt · đã gộp |
| Đ-14 | DDL `masterdata`, `fleet`; quy tắc hạng GPLX theo khối lượng; `fleet` được gọi `identity` | 1, 2, 3 | Chốt (dữ liệu GPLX cần đối chiếu luật) · đã gộp |
| Đ-15 | BR-22 cấm tự duyệt lần sửa của chính mình | 2 | Chốt · đã gộp |
| Đ-16 | Tài xế nghỉ: cảnh báo `DRIVER_ON_LEAVE` trong BR-09 | 2 | Chốt · đã gộp |
| Đ-17 | Hàng còn trên xe sau giao thất bại, từ chối một phần, huỷ muộn | 2, 4, 5 | Chốt · đã gộp |
| Đ-18 | Giấy vận tải ở giai đoạn 1: hiện trong ứng dụng tài xế và in PDF | 2, 3, 5, 10 | Chốt (trường bắt buộc cần đối chiếu luật) · đã gộp |
| Đ-19 | SOS ngoài giờ: danh sách trực, số gọi trực, leo thang | 2, 5, 6 | Chốt · đã gộp |
| Đ-20 | Phân quyền bằng jCasbin thay cho `@PreAuthorize("hasAuthority…")` (ADR-18) | 7, 9 | Chốt · đã gộp |
| Đ-21 | Máy chủ build bằng Maven thay cho Gradle; giao diện là React build tĩnh do Caddy phục vụ (ADR-19) | 8, 9, 10 | Chốt · đã gộp |
| Đ-22 | Redis làm cache chính và kênh tin giữa các máy chủ (ADR-20) | 1, 4, 8 | Chốt · đã gộp |
| Đ-23 | Casbin dùng JDBC adapter (`identity.casbin_rule`) và watcher Redis (ADR-21; adapter thay ở ADR-25); bỏ `role_permissions`, `user_roles` | 3, 7 | Chốt · đã gộp |
| Đ-24 | Ranh giới phân hệ: 8 luồng phải lấy dữ liệu của phân hệ không được gọi; bảng phụ thuộc mới; 5 sự kiện mới (ADR-22) | 1, 2, 3, 4 | Chốt · đã gộp |
| Đ-25 | Bốn loại đánh dấu quyền cho use case; `SYSTEM` không phải vai trò Casbin; đường dẫn `/p/` trong Caddyfile (ADR-23) | 4, 7, 8 | Chốt · đã gộp |
| Đ-26 | Bảng tổng hợp endpoint bổ sung | 4 | Chốt · đã gộp |
| Đ-27 | Rà soát lần 3: `driver_user_id` chép vào chuyến; cách trả cảnh báo và mã lý do khi gán; DDL `code_counters`; các chỗ thiếu nhỏ | 1, 3, 4, 5 | Chốt · đã gộp |
| Đ-28 | Nghe sự kiện cũng là phụ thuộc trong Modulith: 18 vòng; sự kiện giữa phân hệ chuyển vào `shared.events` (ADR-24) | 1, 4, 9 | Chốt · đã gộp |
| Đ-29 | Rà soát lần 4: sự kiện `StopTaskChanged` cho trạng thái đơn; `CHECK` còn thiếu; toạ độ tại thao tác giữ 24 tháng ở `event_locations`; `/audit-log`, `/exports/{id}`, điểm `SKIPPED` | 1, 2, 3, 4, 7 | Chốt · đã gộp |
| Đ-30 | Đợt 0 (2026-11-28): nhánh chính `master`; ảnh `redis:8`; RustFS thay MinIO để giả lập S3 cục bộ; lệnh kiểm giao diện `pnpm verify`; ESLint 10 với `@eslint-react`; chính sách chuỗi cung ứng cho pnpm và Dependabot | 6, 7, 8, 9, 11, ADR-19, ADR-20 | Chốt · đã gộp |
| Đ-31 | P01 (2026-11-29): `Idempotency-Key` không bắt buộc, khoá sai → 400, khác thân → 409 `DUPLICATE`; bảng `shared.processed_events` cho nơi nhận sự kiện idempotent | 1, 3, 4 | Chốt · đã gộp |
| Đ-32 | P02 (2026-12-01): adapter Casbin tự viết trên `JdbcClient` (ADR-25); dữ liệu khởi tạo vai trò (`R__zz_`, chỉ ghi dòng `p` cho vai trò mới); nhận biết use case cho ArchUnit; mã lỗi khi ghi chính sách; đồng bộ nhiều máy chủ; `x-permission` và `/audit-log` | 0, 1, 3, 4, 7, 9, 10, 11, ADR-21, ADR-25 | Chốt · đã gộp |
| Đ-33 | P03 (2026-12-02): hạ tầng AWS và triển khai: hai kho ECR (`tms-app`, `tms-postgres`), bộ nhớ `staging` đặt qua biến, log container đi bằng `awslogs`, snapshot trước triển khai do `deploy-prod` dọn, chi tiết S3 và ngân sách, đường volume PostgreSQL 18, CSP, thời gian giữ WAL (ADR-26), `bootstrap.sh`, ảnh cơ sở dữ liệu dựng từ `postgres:18`, Trivy chỉ chặn lỗ hổng đã có bản vá ở `tms-postgres` | 7, 8, 9, 11 | Chốt · đã gộp |
| Đ-34 | P04 (2026-12-03): cấp `DELETE` cho `tms_app` trên `identity.user_branches`; chặn mất tài khoản `ACTIVE` cuối cùng giữ `user.manage` (`422 LAST_USER_MANAGER`); bổ sung endpoint xem/thu hồi từng phiên thiết bị và lưu trữ vai trò tuỳ chỉnh | 3, 4, 7 | Chốt · đã gộp |
| Đ-35 | P08 (2026-12-07): sửa đơn không xoá dòng (`order_items.archived_at`), đơn khác `UNASSIGNED` không đổi được điểm và dòng hàng; file xuất ở bucket `…-proofs` tiền tố `exports/` | 2, 3, 4, 6, 8 | Chốt · đã gộp |
| Đ-36 | P08 (2026-12-07): `POST /orders/{id}/uploads` để văn phòng tải ảnh cho đơn trả hàng; đơn trả chỉ nhận ảnh đã tải lên cho chính đơn đó | 4 | Chốt · đã gộp |
| Đ-37 | P09 (2026-12-07): chặn hẹn lại điểm đang trong chuyến; `GET /driver/trips/{id}`, `visibleTripIds`; sự kiện tài xế đến muộn là `CONFLICT`; `waybill_version`; `dispatch` nghe `OrderUpdated`; quy tắc gộp điểm dừng | 2, 3, 4, 5 | Chốt · gộp dần theo task |
| Đ-38 | P10 (2026-12-08): luật tải khi gán, giấy tờ thiếu, giờ dự kiến bắt buộc, kiểm lại khi sửa và gửi; sửa, huỷ chuyến; nhắc hạn; việc cần xử lý; màn hình điều phối | 2, 4 | Chốt · đã gộp |
| Đ-39 | P11 (2026-12-09): cột `stops.actual_seq` và lý do `STOPS_REORDERED`; quy tắc tiến mốc sai thứ tự (BR-11); hợp đồng `POST /driver/uploads`; `captureFallbackKeys` và `reasonCode` trong `events:batch`; chuyển `EN_ROUTE` tự động | 2, 3, 4, 5 | Chốt · đã gộp |
| Đ-56 | P26 (2026-12-15): khung triển khai và bảo trì 03:00–06:00 (thay 22:00–05:00), sao lưu full và differential dời 02:00 → 03:30 | 8 | Chốt · đã gộp |
| Đ-59 | Tham số lọc ở máy chủ cho `/audit-log` (`action`) và `/paperwork` (`orderCode`, `from`, `to`) (2026-12-18) | 4 | Chốt · đã gộp |
| Đ-60 | Quyết định ngày 2026-12-22 sau đợt rà soát (DEC-01 đến DEC-21), kèm danh sách còn chờ xác nhận và còn mở | 2, 5 | Đã ghi vào tab; chưa hiện thực, một phần tạm quyết |
| Đ-61 | Lỗi của một sự kiện tài xế không làm hỏng cả lô; `503 SERVICE_UNAVAILABLE` cho lỗi tạm thời (2026-12-22) | 4, 5 | Chốt · đã gộp |
| Đ-62 | Bàn giao sự kiện tài xế không gửi được cho văn phòng: bảng, endpoint, hai sự kiện; SOS bị từ chối; mẫu vị trí bị từ chối (2026-12-23) | 3, 4, 7 | Chốt · đã gộp |
| Đ-63 | Hàng chưa sẵn sàng, điểm lấy hẹn lại, huỷ muộn còn hàng trên xe (2026-12-23) | 2, 4, 5 | Chốt · đã gộp |
| Đ-64 | Gửi chuyến hỏi lại cảnh báo mới BR-09 (2026-12-24) | 2, 4 | Chốt · đã gộp |
| Đ-65 | Chuyển chuyến khi đơn vừa huỷ: khoá đơn, `409` (2026-12-24) | 1, 4 | Chốt · đã gộp |
| Đ-66 | SOS ngoài ca: cờ `outside_shift`, tên và số điện thoại tài xế ở danh sách việc, lời báo thật trên ứng dụng (2026-12-24) | 3, 4, 5 | Chốt · đã gộp |
| Đ-67 | Buộc đổi mật khẩu ở máy chủ: đường được phép, mã `PASSWORD_CHANGE_REQUIRED`, thu hồi phiên khác, thời gian trả lời đăng nhập (2026-12-24) | 4, 5, 7 | Chốt · đã gộp |
| Đ-68 | Thay đổi đến sau khi chốt kỳ: bảng `period_discrepancies`, danh sách, thông báo, bỏ qua (2026-12-25) | 2, 3, 4, 7 | Chốt · đã gộp |
| Đ-69 | Ngưỡng duyệt sửa số liệu tính cộng dồn; đổi ngày nghiệp vụ phải duyệt; tìm chuyến không có giờ dự kiến (2026-12-25) | 2, 4 | Chốt · đã gộp, kế toán chưa xác nhận |
| Đ-70 | Bảng kê nói rõ km chung của chuyến, người bốc xếp không ghi nhận, tham số ảnh hưởng kỳ đang mở (2026-12-25) | 2, 4 | Chốt · đã gộp |
| Đ-71 | Việc còn dở trước khi chốt kỳ: báo cáo, xác nhận từng loại, từ chối lần sửa sau khi chốt (2026-12-26) | 2, 3, 4 | Chốt · đã gộp, kế toán chưa xác nhận |
| Đ-72 | Siết đăng nhập, mã phiên, khoá chống gửi trùng và cỡ yêu cầu (2026-12-26) | 4, 7 | Chốt · đã gộp |
| Đ-73 | Giờ kết thúc ca, chạy khi chưa nhận chuyến, mục tiêu chỉ số vào cài đặt (2026-12-26) | 2, 4 | Chốt · đã gộp |
| Đ-74 | Cảnh báo cho điều phối: chuyến chưa nhận, chưa chạy, sắp trễ, tài xế bị ngưng, dữ liệu lệch (2026-12-26) | 1, 2, 3, 4 | Chốt · đã gộp; các mức phút chờ điều phối |
| Đ-75 | Ghim bản đồ cho địa chỉ nhập tay trong đơn (2026-12-26) | 6 | Chốt · đã gộp; khoá Vietmap và bản đồ nền còn chờ (DEC-21) |
| Đ-76 | Ghi thao tác tài xế trước khi có GPS, hỏi quyền trước khi kiểm dữ liệu, siết dữ liệu danh mục (2026-12-26) | 4, 5, 7, 8 | Chốt · đã gộp; ý 4 phần `required` làm ở Đ-77 |
| Đ-77 | Lấy khung ảnh ngay lúc bấm, chuyến quá giờ còn chạy trên bảng hôm nay, khách đã lưu trữ, dữ liệu CSDL không nhận, trường bắt buộc trong openapi (2026-12-26) | 2, 4, 5 | Chốt · đã gộp |

Nguồn gốc các mục:
- Đ-01 đến Đ-06: phát hiện khi đọc lần đầu.
- Đ-07 đến Đ-16: phát sinh trong lúc chốt các điểm trên.
- Đ-17 đến Đ-19: quy tắc nghiệp vụ tài liệu còn bỏ ngỏ, đã hỏi và chốt.
- Đ-20 đến Đ-23: quyết định công nghệ của chủ dự án (Casbin, Maven, Redis).
- Đ-24 đến Đ-26: rà soát chéo toàn bộ tài liệu.

Đ-01…Đ-26 chốt ngày 2026-11-26; Đ-27…Đ-29 ngày 2026-11-27; Đ-30 ngày 2026-11-28 (khi dựng khung repo ở P00); Đ-31 ngày 2026-11-29 (P01); Đ-32 ngày 2026-12-01 (P02); Đ-33 ngày 2026-12-02 (P03).

Các điểm **không** nằm trong file này vì đang chờ thử nghiệm hoặc chờ khách hàng, và tài liệu đã có cách làm mặc định cho từng điểm:
- API thiết bị GSHT (M2, ADR-08).
- Dịch vụ tìm địa chỉ (M1, ADR-15).
- Thư viện Web Push (Đợt 0, ADR-16).
- Thư viện xuất PDF (Đợt 6, ADR-17).
- Danh sách điện thoại được hỗ trợ (M2).
- Mẫu bảng kê (M3).
- Tên miền (M1).
- Công thức chỉ số vận hành và tiêu chí nghiệm thu từng chức năng (M1).
- Nơi đặt dữ liệu (AWS Singapore; câu 63 khảo sát).
- Thời hạn lưu ảnh (câu 62 khảo sát).

---

## Đ-01. Số phân hệ

**Vênh:** tab 1 và sơ đồ thành phần ghi "12 phân hệ", nhưng bảng phân hệ và danh sách schema liệt kê 14 tên.

**Chốt:** hệ thống có **14 phân hệ**: `shared`, `identity`, `audit`, `settings`, `notification`, `masterdata`, `fleet`, `order`, `dispatch`, `execution`, `tracking`, `documents`, `settlement`, `reporting`. `shared` cũng là một module với Spring Modulith (module dùng chung) và nằm trong `ApplicationModules.verify()`. Sửa câu mở đầu tab 1, chú thích sơ đồ và mục "Đợt 0" ở tab 10 ("khung 14 phân hệ").

## Đ-02. Kết quả xử lý sự kiện tài xế

**Vênh:** cột `driver_events.result` chỉ cho phép `APPLIED`, `APPLIED_WITH_FLAGS`, `CONFLICT`, nhưng `events:batch` trả thêm `DUPLICATE` và `REJECTED`.

**Chốt:**
- Bảng `driver_events` chỉ lưu sự kiện **đã được ghi**, nên giữ nguyên CHECK 3 giá trị.
- `DUPLICATE` chỉ có trong phản hồi API: `eventId` đã có trong bảng, máy chủ không ghi lần hai.
- `REJECTED` **không được lưu** vào `driver_events`. Lý do: BR-15 trả lại kết quả cũ cho cùng `eventId`. Nếu lưu `REJECTED` (ví dụ do ảnh chưa lên S3) thì lần gửi lại sau khi ảnh đã lên vẫn nhận `REJECTED` mãi. Không lưu thì ứng dụng sửa xong và gửi lại cùng `eventId` sẽ được xử lý bình thường.
- Để theo dõi `REJECTED` (cảnh báo "> 1% trong 1 giờ", tab 8): bộ đếm Micrometer `tms.driver_events.received{result=…}`, kèm một dòng log JSON có `eventId`, `type`, mã lý do. Log không chứa toạ độ hay nội dung payload.
- Trong OpenAPI, tách hai kiểu riêng: `DriverEventStoredResult` (3 giá trị, dùng cho đọc lịch sử) và `DriverEventBatchResult` (5 giá trị, dùng trong phản hồi `events:batch`).

## Đ-03. `capture_fallback` và mã 426

**Vênh 1:** tab 5 yêu cầu gắn cờ `capture_fallback` trên Proof khi dùng `<input capture>`, nhưng DDL `execution.proofs` không có cột này.

**Chốt:** thêm cột vào `execution.proofs`:

```sql
capture_fallback boolean not null default false
```

Payload của sự kiện có ảnh mang thêm `captureFallback: boolean` cho từng ảnh. Chỉ số "Bằng chứng đúng yêu cầu" vẫn tính ảnh fallback là hợp lệ, nhưng báo cáo hiện số ảnh fallback theo tài xế và theo máy.

**Vênh 2:** tab 5 nói ứng dụng quá cũ "nhận mã 426 kèm yêu cầu cập nhật, nhưng sự kiện đã gửi vẫn được ghi". Mã 426 lại không có trong bảng mã lỗi ở tab 4, và chưa rõ khi đó ứng dụng xoá hàng chờ thế nào.

**Chốt:**
- Thêm vào bảng mã lỗi: `426 APP_VERSION_UNSUPPORTED`, dùng khi bản ứng dụng thấp hơn tham số `driver.min_app_version` (bảng cài đặt, PLT-05; mỗi lần phát hành thì nâng lên để luôn hỗ trợ 2 bản gần nhất).
- Ứng dụng gửi phiên bản qua header `X-App-Version` trên mọi yêu cầu.
- Với `POST /driver/events:batch`, máy chủ **vẫn xử lý cả lô**. Phản hồi 426 là Problem Details có thêm hai trường mở rộng `results[]` và `serverTime`, giống hệt phản hồi 200. Ứng dụng xoá hàng chờ theo `results` như thường, rồi chặn màn hình bằng thông báo cập nhật.
- Các endpoint khác trả 426 mà không xử lý yêu cầu.

## Đ-04. Trạng thái `TRANSFERRED`

**Vênh:** chữ của BR-26 ("chuyến cũ sang `TRANSFERRED` và kết thúc phần đã làm") đọc như trạng thái cuối. Sơ đồ vòng đời chuyến (trang 18) và phụ lục A.1 của kế hoạch lại vẽ `Chuyển xe → Hoàn thành`.

**Chốt theo sơ đồ:**
- `TRANSFERRED` là **trạng thái trung gian**: `IN_PROGRESS → TRANSFERRED → COMPLETED`. Không huỷ được chuyến đang `TRANSFERRED`.
- `TRIP_COMPLETED` có tiền điều kiện mới: chuyến `IN_PROGRESS` **hoặc** `TRANSFERRED`, và mọi điểm đã kết thúc. Điểm có toàn bộ việc `TRANSFERRED` cũng tính là đã kết thúc. Tài xế nhập km cuối như thường; xe hỏng không đọc được đồng hồ thì dùng `odometerBroken` (BR-14).
- Sự kiện `TripCompleted` của chuyến cũ vẫn được phát để tính dữ kiện phát sinh cho **phần đã chạy**. Chuyến mới có `transferred_from_trip_id` để báo cáo nối hai chuyến lại.
- Sửa câu BR-26 thành: "…chuyến cũ sang `TRANSFERRED`; khi tài xế kết thúc phần đã làm thì chuyến cũ sang `COMPLETED`".

**Bổ sung cho điểm dừng** (danh sách trạng thái chưa có trường hợp này): thêm `TRANSFERRED` vào `stops.status`.
- Trạng thái điểm tính từ các việc, **bỏ qua việc `TRANSFERRED`**.
- Mọi việc của điểm đều `TRANSFERRED` thì điểm là `TRANSFERRED`, không phải `CANCELLED`. Như vậy "điểm bị huỷ" (do điều phối) và "điểm chuyển sang xe khác" không lẫn vào nhau trong chỉ số và dữ kiện "Số điểm dừng".
- Ví dụ: điểm có một việc `DONE` và một việc `TRANSFERRED` thì điểm là `DONE`.

```sql
-- dispatch.stops
status text not null default 'PENDING' check (status in
  ('PENDING','EN_ROUTE','ARRIVED','IN_SERVICE','DONE','DONE_WITH_ISSUES',
   'FAILED','SKIPPED','CANCELLED','TRANSFERRED'))
```

## Đ-05. Các bảng chưa có DDL

Tab 3 chỉ có DDL cho bảng chính. Dưới đây là DDL tham chiếu cho các bảng tài liệu có nhắc tới nhưng chưa định nghĩa. Quy ước giữ như tab 3: `<cột chung>` là khối cột bắt buộc; bảng chỉ ghi thêm thì không có `updated_*` và `version`.

### Bảng có cấu trúc chốt ngay

```sql
-- identity: đồng ý xử lý dữ liệu vị trí (PLT-06, BR-28)
create table identity.consents (
  id uuid primary key default uuidv7(), company_id uuid not null,
  user_id uuid not null references identity.users(id),
  policy_version text not null,
  granted_at timestamptz not null, withdrawn_at timestamptz,
  device_id uuid, ip inet,
  created_at timestamptz not null default now()
);
-- mỗi người chỉ có một đồng ý còn hiệu lực
create unique index uq_consents_active on identity.consents (user_id) where withdrawn_at is null;

-- identity: đăng ký Web Push (PLT-03). Bảng kỹ thuật, được xoá khi nhà cung cấp trả 404/410
create table identity.push_subscriptions (
  id uuid primary key default uuidv7(), company_id uuid not null,
  user_id uuid not null references identity.users(id),
  device_id uuid not null,
  endpoint text not null unique, p256dh text not null, auth text not null,
  created_at timestamptz not null default now(), last_success_at timestamptz
);

-- shared: khoá chống gửi trùng (Idempotency-Key, giữ 24 giờ)
create table shared.idempotency_keys (
  user_id uuid not null, key uuid not null,
  company_id uuid not null,
  request_method text not null, request_path text not null, request_hash text not null,
  response_status smallint, response_body jsonb,
  created_at timestamptz not null default now(),
  primary key (user_id, key)
);
-- cùng khoá mà request_hash khác thì trả 409 DUPLICATE

-- dispatch: lịch sử gán, đổi, nhận, từ chối (DSP-01) và lần xác nhận cảnh báo (BR-09). Chỉ ghi thêm
create table dispatch.trip_assignments (
  id uuid primary key default uuidv7(), company_id uuid not null,
  trip_id uuid not null references dispatch.trips(id),
  action text not null check (action in
    ('ASSIGNED','UNASSIGNED','DISPATCHED','RECALLED','ACCEPTED','REJECTED','TRANSFERRED')),
  vehicle_id uuid, trailer_id uuid, driver_id uuid, carrier_id uuid,
  acknowledged_warnings text[] not null default '{}',  -- SCHEDULE_OVERLAP, NO_SHARE_CUSTOMER, OVER_PALLET_CAPACITY (Đ-06), DRIVER_ON_LEAVE (Đ-16)
  reason_code text, note text,
  occurred_at timestamptz not null, actor_user_id uuid,
  created_at timestamptz not null default now()
);

-- dispatch: sửa số liệu sau hoàn thành (BR-22)
create table dispatch.corrections (
  <cột chung>,
  trip_id uuid not null references dispatch.trips(id),
  stop_id uuid references dispatch.stops(id),
  field text not null check (field in
    ('ODOMETER_START','ODOMETER_END','ARRIVED_AT','WORK_STARTED_AT','DONE_AT','DEPARTED_AT','HANDLED_BY')),
  old_value text, new_value text not null,
  deviation_pct numeric(6,2),
  reason_code text not null, reason_text text,
  status text not null check (status in ('APPLIED','PENDING_APPROVAL','REJECTED')),
  decided_by uuid, decided_at timestamptz, decision_note text,
  check (decided_by is null or decided_by <> created_by)  -- Đ-15
);

-- execution: nối ca và chuyến (chuyến nhiều ngày thuộc nhiều ca)
create table execution.shift_trips (
  shift_id uuid not null references execution.shifts(id),
  trip_id uuid not null,
  company_id uuid not null,
  primary key (shift_id, trip_id)
);

-- documents: chứng từ gốc (DOC-01, BR-20)
create table documents.paperwork (
  <cột chung>,
  order_id uuid not null unique,  -- ordering.orders
  customer_id uuid not null, driver_id uuid,  -- để lọc "còn nợ theo tài xế / theo khách"
  status text not null check (status in
    ('NOT_REQUIRED','NOT_COLLECTED','COLLECTED_BY_DRIVER','RECEIVED_BY_OFFICE','RETURNED_TO_CUSTOMER')),
  return_required boolean not null default false,
  collected_at timestamptz, collected_event_id uuid,
  received_at timestamptz, received_by uuid,
  returned_at timestamptz, returned_by uuid,
  note text
);

-- tracking: ghép mã thiết bị GSHT với xe (TRK-02)
create table tracking.device_mappings (
  <cột chung>,
  device_id text not null,            -- mã thiết bị phía nhà cung cấp
  vehicle_id uuid not null,           -- fleet.vehicles
  plate_normalized text not null,
  active_from timestamptz not null, active_to timestamptz
);
create unique index uq_device_mappings_active on tracking.device_mappings (device_id) where active_to is null;

-- tracking: đường đi rút gọn của chuyến, lưu trước khi xoá phân vùng vị trí
create table tracking.trip_tracks (
  trip_id uuid primary key, company_id uuid not null,
  vehicle_id uuid,
  path geography(LineString,4326) not null,
  point_count int not null, tolerance_m numeric(6,1) not null,
  created_at timestamptz not null default now()
);

-- tracking: 1% phản hồi gốc của API thiết bị, giữ 7 ngày để đối chiếu
create table tracking.provider_raw_samples (
  id bigint generated always as identity primary key,
  received_at timestamptz not null default now(),
  payload jsonb not null  -- đã bỏ thông tin nhạy cảm
);

-- settlement: đề nghị mở lại kỳ (BR-25). Người duyệt khác người đề nghị, kiểm cả ở DB
create table settlement.period_reopen_requests (
  <cột chung>,
  period_id uuid not null references settlement.settlement_periods(id),
  reason_code text not null, reason_text text,
  status text not null default 'PENDING' check (status in ('PENDING','APPROVED','REJECTED')),
  decided_by uuid, decided_at timestamptz, decision_note text,
  check (decided_by is null or decided_by <> created_by)
);

-- settlement: đường dẫn ảnh có hạn trong bảng kê (/p/{code})
create table settlement.photo_links (
  code text primary key,              -- ngẫu nhiên, ≥ 128 bit, base62
  company_id uuid not null,
  proof_id uuid not null, s3_key text not null,
  expires_at timestamptz not null,
  created_at timestamptz not null default now()
);

-- shared: việc xuất file chạy nền (bảng kê, đơn hàng ra Excel/PDF)
create table shared.export_jobs (
  <cột chung>,
  kind text not null check (kind in ('ORDERS_XLSX','STATEMENT_XLSX','STATEMENT_PDF','REPORT_XLSX','DRIVER_DATA_ZIP')),
  params jsonb not null,
  status text not null default 'QUEUED' check (status in ('QUEUED','RUNNING','DONE','FAILED')),
  s3_key text, error_code text, finished_at timestamptz
);

-- shared: bộ đếm mã hiển thị theo tháng (DH-yymm-nnnnn, CX-yymm-nnnnn; ADR-14). Bổ sung ngày 2026-11-27 khi rà soát
-- Tăng bằng: insert … on conflict (company_id, prefix, yymm) do update set last_value = last_value + 1 returning last_value
create table shared.code_counters (
  company_id uuid not null,
  prefix text not null check (prefix in ('DH','CX')),
  yymm char(4) not null,               -- theo giờ Việt Nam
  last_value integer not null,
  primary key (company_id, prefix, yymm)
);
```

Thêm cột cho các bảng đã có DDL:

```sql
-- settlement.settlement_periods: ghi nhận khách xác nhận (RPT-01)
customer_confirmed_on date, customer_confirmed_by text, customer_confirmation_note text
```

### Bảng ngoại lệ, sự cố, dữ kiện phát sinh, giấy tờ

```sql
-- execution: ngoại lệ tại điểm (DRV-06, BR-13). Chỉ ghi thêm; việc xử lý nằm ở dispatch.work_items
create table execution.stop_issues (
  id uuid primary key default uuidv7(), company_id uuid not null,
  event_id uuid not null references execution.driver_events(id),
  trip_id uuid not null, stop_id uuid not null, stop_task_id uuid not null, order_id uuid not null,
  issue_type text not null check (issue_type in
    ('NOT_READY','SHORT','OVER','WRONG_GOODS','DAMAGED','PARTIAL_REJECT')),  -- Đ-12
  reason_code text not null,          -- settings.reason_codes nhóm ISSUE
  note text,
  created_at timestamptz not null default now()
);
create table execution.stop_issue_items (
  stop_issue_id uuid not null references execution.stop_issues(id),
  seq smallint not null,
  order_item_id uuid,                 -- null khi đơn chỉ có tổng
  expected_qty numeric(12,3), actual_qty numeric(12,3) not null,
  unit text,
  primary key (stop_issue_id, seq)
);

-- execution: sự cố và SOS (DRV-08)
create table execution.incidents (
  id uuid primary key default uuidv7(), company_id uuid not null,
  event_id uuid not null references execution.driver_events(id),
  trip_id uuid not null, vehicle_id uuid, driver_id uuid,
  is_sos boolean not null default false,
  incident_type text,                 -- settings.reason_codes nhóm INCIDENT; null với SOS
  note text, geo geography(Point,4326),
  occurred_at timestamptz not null,
  created_at timestamptz not null default now()
);

-- execution: dữ kiện phát sinh (tab 2). Dạng hàng-dọc để phân hệ cước sau này
-- ánh xạ fact_type → thành phần giá mà không đổi cấu trúc. Tính lại khi sửa số liệu (kỳ chưa chốt)
create table execution.billable_facts (
  <cột chung>,
  trip_id uuid not null, order_id uuid, stop_id uuid,
  fact_type text not null check (fact_type in
    ('TOTAL_KM','LOADED_KM','EMPTY_KM','STOP_COUNT','WAIT_MIN','HANDLING_MIN','HANDLED_BY',
     'OVERNIGHT_COUNT','REDELIVERY_COUNT','LATE_CANCEL','RETURN','WEIGHT_KG','VOLUME_M3',
     'PACKAGES','PALLETS','VEHICLE_TYPE_USED')),
  value_numeric numeric(14,3), value_text text,
  flags text[] not null default '{}',  -- distance_unavailable, odometer_from_device, odometer_anomaly (dòng TOTAL_KM, Đ-41), backfilled, edited
  revision int not null default 1,
  source_event_id uuid,                -- TRIP_COMPLETED hoặc lần sửa gây ra lần tính này
  unique nulls not distinct (trip_id, order_id, stop_id, fact_type)
);

-- fleet: giấy tờ xe và tài xế (MDM-02, MDM-03, FLM-01)
create table fleet.compliance_documents (
  <cột chung>,
  owner_type text not null check (owner_type in ('VEHICLE','DRIVER')),
  owner_id uuid not null,
  doc_type text not null,             -- fleet.compliance_document_types.code (Đ-14)
  doc_no text, issued_on date, expires_on date,
  license_classes text[] not null default '{}',  -- chỉ cho GPLX; một thẻ có thể ghi nhiều hạng
  license_scheme text check (license_scheme in ('LEGACY_2017','LAW_2024')),  -- GPLX cấp trước / từ 01/01/2025
  photo_keys text[] not null default '{}',
  last_reminder_days smallint,        -- 30, 15, 7 hoặc 0 (đã hết hạn); tránh nhắc trùng
  archived_at timestamptz
);
```

DDL của các phân hệ `shared`, `identity`, `settings`, `notification` ở Đ-13; của `masterdata` và `fleet` ở Đ-14.

## Đ-06. Số pallet khi gán xe

**Vênh:** loại xe có khai báo số pallet và đơn có `total_pallets`, nhưng BR-07 chỉ kiểm kg và m³.

**Chốt (quyết định ngày 2026-11-26):** pallet **chỉ cảnh báo, không chặn**.
- BR-07 giữ nguyên.
- Thêm một trường hợp cảnh báo vào **BR-09**: số pallet lớn nhất tích luỹ theo thứ tự điểm vượt sức chứa pallet của loại xe. Mã cảnh báo `OVER_PALLET_CAPACITY`.
- Chỉ xét khi **cả hai** cùng có số liệu: các đơn có số pallet và loại xe có khai báo sức chứa pallet. Thiếu một trong hai thì bỏ qua.
- Điều phối xác nhận qua `acknowledgedWarnings` như các cảnh báo khác của BR-09; lần xác nhận lưu ở `dispatch.trip_assignments`.
- Kiểm thử: `BR09_warnsOverPalletCapacity` và `BR09_skipsPalletCheckWhenCapacityUnknown`.

## Đ-07. Sự kiện cho `settlement` phải mang đủ dữ liệu

**Vênh:** tab 4 quy định sự kiện mang "ít dữ liệu nhất có thể; nơi nhận cần thêm thì gọi API của phân hệ phát". Nhưng tab 1 lại cấm `settlement` gọi `order`, `dispatch`, `execution`. Như vậy `settlement` không có cách nào lấy km, mốc giờ, khối lượng, ảnh để dựng dòng bảng kê.

**Chốt:** các sự kiện mà `settlement` nhận là ngoại lệ có chủ đích của quy tắc "ít dữ liệu". Chúng mang **ảnh chụp dữ liệu đủ dựng dòng bảng kê** tại thời điểm phát (event-carried state transfer). Đây đúng là điều ADR-13 muốn: dòng bảng kê không phụ thuộc dữ liệu vận hành về sau.
- `OrderCompleted`: mã đơn, khách hàng, hợp đồng, mã tham chiếu, loại đơn, các điểm (địa điểm, khung giờ, kết quả, `attempt_no`, bên gây ra), khối lượng thực giao, cờ huỷ muộn, đơn trả hàng liên kết.
- `StopTaskCompleted`: kết quả (`status`), mốc giờ, người nhận thực tế, danh sách bằng chứng `[{proofId, kind, s3Key}]`, `paperworkCollected`, cờ `backfilled`.
- `TripCompleted`: xe (hoặc nhà xe và biển số thuê ngoài), tài xế, loại xe thực dùng, km đầu và cuối, mốc đến và rời của từng điểm (Đ-24).
- Dữ kiện phát sinh đi theo sự kiện riêng ở Đ-08.

Mỗi sự kiện loại này có thêm `schemaVersion` để đổi cấu trúc sau này mà không làm hỏng các bản ghi `event_publication` cũ.

## Đ-08. Tên sự kiện và hai sự kiện bổ sung

**Vênh 1:** tab 1 (và CLAUDE.md) ghi `settlement` nghe `StopCompleted`, nhưng bảng sự kiện ở tab 4 chỉ có `StopTaskCompleted`.

**Chốt:** dùng **`StopTaskCompleted`** (phát bởi `dispatch`, theo từng việc tại điểm). Sửa câu ở tab 1.

**Vênh 2:** dữ kiện phát sinh do `execution` tính sau `TripCompleted`, còn kết quả sửa số liệu (BR-22) được áp ở `dispatch`. Hiện chưa có sự kiện nào đưa hai thứ này sang `settlement`. Nếu `settlement` tự tính từ `TripCompleted` thì sẽ chạy đua với `execution`.

**Chốt:** thêm hai sự kiện:

| Sự kiện | Phát bởi | Khi | Nơi nhận |
|---|---|---|---|
| `CorrectionApplied` | dispatch | Lần sửa có hiệu lực (ngay, hoặc sau khi Kế toán duyệt) | execution (tính lại dữ kiện), settlement (gắn cờ `edited`), reporting |
| `BillableFactsRecorded` | execution | Tính xong hoặc tính lại dữ kiện của một chuyến; mang toàn bộ dữ kiện và `revision` | settlement (cập nhật dòng bảng kê) |

Nơi nhận bỏ qua bản có `revision` nhỏ hơn hoặc bằng bản đã có, để giữ idempotent khi sự kiện đến không theo thứ tự.

## Đ-09. Quyền DB cho phân vùng và bảng kỹ thuật

**Vênh:** vai trò `tms_app` không sở hữu bảng. PostgreSQL chỉ cho chủ sở hữu bảng cha tạo hoặc gắn phân vùng, và chỉ chủ sở hữu mới `DROP` được phân vùng. Như vậy việc nền "tạo trước phân vùng tháng" và "xoá phân vùng quá hạn" (tab 1) chạy bằng `tms_app` sẽ lỗi quyền. Ngoài ra danh sách bảng `tms_app` được `DELETE` (tab 3) chưa có `push_subscriptions` (tab 5 yêu cầu xoá khi nhận 404/410).

**Chốt:**
- Viết hai hàm `SECURITY DEFINER`, thuộc sở hữu của `tms_owner`, chỉ cấp `EXECUTE` cho `tms_app`:
  - `tracking.ensure_location_partitions(months_ahead int)` tạo các phân vùng còn thiếu.
  - `tracking.drop_location_partition(month date)` từ chối nếu chưa có `trip_tracks` cho các chuyến trong tháng đó.
  - Cả hai đặt `search_path` cố định và chỉ thao tác trên `tracking.location_points`.
- Không dùng pg_partman, vì đó là thêm thành phần hạ tầng (cần ADR) cho một việc chỉ vài chục dòng SQL.
- Mở rộng danh sách bảng `tms_app` được `DELETE`: `identity.push_subscriptions`, `identity.user_sessions`, `shared.idempotency_keys`, `shared.rate_limit_buckets`, `tracking.provider_raw_samples`, `shared.export_jobs`, `settlement.photo_links` (đã hết hạn), cộng với các bảng kỹ thuật đã có (phiên, `shedlock`, `event_publication`). Riêng `identity.casbin_rule` (bảng của thư viện Casbin, Đ-23) được `INSERT, UPDATE, DELETE`.
- Thêm vào bảng việc chạy nền (tab 1): dọn `idempotency_keys` quá 24 giờ, `provider_raw_samples` quá 7 ngày, `export_jobs` và file xuất quá 7 ngày, `user_sessions` quá 90 ngày, `photo_links` đã hết hạn. Các việc này chạy cùng việc dọn hằng ngày lúc 03:00.

## Đ-10. Nhận log từ ứng dụng tài xế

**Vênh:** tab 5 yêu cầu ứng dụng "gửi log về máy chủ" khi sự kiện bị `REJECTED` và khi `navigator.storage.persist()` bị từ chối, nhưng danh mục endpoint ở tab 4 không có endpoint nào nhận log.

**Chốt:** thêm endpoint `POST /api/v1/driver/client-logs`, quyền `driver.self`.
- Mỗi lần gửi tối đa 50 dòng, mỗi dòng có `level`, `code`, `message` ≤ 500 ký tự, `deviceTime`, `appVersion`.
- Máy chủ ghi ra log JSON lên CloudWatch, **không lưu vào cơ sở dữ liệu**.
- Ứng dụng không gửi toạ độ, số điện thoại hay nội dung payload.
- Giới hạn 10 lần gọi mỗi phút cho mỗi thiết bị; vượt thì trả 429 `RATE_LIMITED`.

---

## Đ-11. Ma trận quyền và vai trò mặc định

Bản văn bản trích từ PDF làm vỡ bảng quyền ở tab 7. Mình đã đọc lại trực tiếp trên ảnh trang 65–66, rồi đối chiếu với mục 5.2 của kế hoạch và cột "Quyền" trong danh mục endpoint ở tab 4: **ba nguồn khớp nhau**. Dưới đây là dữ liệu khởi tạo, ghi bằng migration `R__`. Năm vai trò này có `is_system = true`: quản trị sửa được tập quyền nhưng không xoá được vai trò.

| Vai trò (`code`) | Quyền |
|---|---|
| `ADMIN` | `user.manage`, `settings.manage`, `masterdata.read`, `masterdata.write`, `contract.write`, `carrier.write`, `fleet.read`, `fleet.write`, `fleet.status`, `order.read`, `order.write`¹, `trip.read`, `trip.dispatch`¹, `map.view`, `paperwork.read`, `statement.read`, `report.read`, `audit.read` |
| `DISPATCHER` | `masterdata.read`, `masterdata.write`, `carrier.write`, `fleet.read`, `fleet.status`, `order.read`, `order.write`, `trip.read`, `trip.dispatch`, `trip.backfill`, `trip.edit_completed`, `workitem.handle`, `map.view`, `paperwork.read`, `statement.read`, `report.read` |
| `ACCOUNTANT` | `masterdata.read`, `contract.write`, `fleet.read`, `order.read`, `trip.read`, `edit.approve`, `map.view`, `paperwork.read`, `paperwork.office`, `statement.read`, `statement.export`, `statement.manage`, `period.close`, `period.reopen.request`, `report.read`, `audit.read.settlement` |
| `DIRECTOR` | `masterdata.read`, `fleet.read`, `order.read`, `trip.read`, `map.view`, `paperwork.read`, `statement.read`, `statement.export`, `period.reopen.approve`, `report.read`, `report.export`, `audit.read`, `sos.escalation`² |
| `DRIVER` | `driver.self` |

¹ "Hỗ trợ" trong bảng tab 7. Về mặt mã đây là quyền bình thường, không có xử lý riêng. Nhật ký thao tác đã ghi `actor_roles` chứa `ADMIN`, nên báo cáo lọc được các thao tác hỗ trợ.

² Quyền mới, thêm ở Đ-19: nhận SOS khi bị leo thang.

Chốt thêm:
- `report.read` và `report.export` là **hai quyền riêng**. Tab 7 gộp chung một dòng, nhưng thực chất BGĐ có cả hai còn các vai trò khác chỉ có `report.read`.
- Phạm vi của `audit.read.settlement` (tab 7 chỉ ghi "nhật ký phần đối soát"): các dòng `audit_log` có `entity_type` thuộc `SettlementPeriod`, `StatementLine`, `StatementVersion`, `PeriodReopenRequest`, `Correction`, `Paperwork`. Lọc ở câu truy vấn của `GET /audit-log` và có kiểm thử quyền riêng cho trường hợp này.

## Đ-12. Danh sách giá trị

### Loại ngoại lệ tại điểm (`stop_issues.issue_type`)

Lấy theo mô tả DRV-06 trong kế hoạch. Domain kiểm tra loại có hợp lệ với loại điểm hay không.

| Mã | Điểm lấy | Điểm giao | Nghĩa |
|---|---|---|---|
| `NOT_READY` | ✔ | | Hàng chưa sẵn sàng |
| `SHORT` | ✔ | ✔ | Lấy / giao thiếu |
| `OVER` | ✔ | ✔ | Lấy / giao thừa |
| `WRONG_GOODS` | ✔ | | Sai hàng |
| `DAMAGED` | | ✔ | Hư hỏng |
| `PARTIAL_REJECT` | | ✔ | Bên nhận từ chối một phần |

Giao thất bại toàn bộ **không** phải StopIssue. Đó là sự kiện `TASK_FAILED` (BR-06), ghi lý do theo nhóm `FAILED`.

### Nhóm lý do (`settings.reason_codes.group_code`) và mã mặc định

Mã mặc định chỉ được chèn nếu chưa có (xem lưu ý về migration ở Đ-13). Quản trị sửa, thêm hoặc lưu trữ được.

| Nhóm | Dùng ở | Mã mặc định |
|---|---|---|
| `ORDER_EDIT` | Sửa đơn (BR-04) | `CUSTOMER_REQUEST`, `DATA_ENTRY_ERROR`, `OTHER` |
| `CANCEL` | Huỷ đơn (BR-04) | `CUSTOMER_CANCELLED`, `GOODS_NOT_READY`, `NO_VEHICLE`, `DUPLICATE_ORDER`, `OTHER` |
| `RESCHEDULE` | Hẹn lại (BR-05) | `RECEIVER_CLOSED`, `RECEIVER_REQUESTED`, `CUSTOMER_REQUESTED`, `OTHER` |
| `FAILED` | Giao thất bại (BR-06) | `RECEIVER_ABSENT`, `RECEIVER_REFUSED`, `WRONG_ADDRESS`, `NO_ACCESS`, `OTHER` |
| `REJECT` | Tài xế từ chối chuyến (BR-29) | `NOT_AVAILABLE`, `VEHICLE_PROBLEM`, `HEALTH`, `OTHER` |
| `ISSUE` | Ngoại lệ tại điểm (BR-13) | `PACKAGING_DAMAGED`, `COUNT_MISMATCH`, `DOCUMENT_MISMATCH`, `OTHER` |
| `SKIP` | Tài xế bỏ qua điểm (BR-11) | `GATE_CLOSED`, `QUEUE_TOO_LONG`, `ROUTE_CHANGE`, `OTHER` |
| `INCIDENT` | Sự cố (DRV-08) | `BREAKDOWN`, `ACCIDENT`, `TRAFFIC_STOP`, `CUSTOMER_REFUSED`, `OTHER` |
| `BACKFILL` | Nhập bù (BR-18) | `NO_PHONE`, `APP_ERROR`, `NO_SIGNAL_LONG`, `OUTSOURCED`, `OTHER` |
| `EDIT` | Sửa số liệu sau hoàn thành (BR-22) | `ODOMETER_MISREAD`, `TIME_MISSED`, `CUSTOMER_DISPUTE`, `OTHER` |
| `REOPEN` | Mở lại kỳ (BR-25) | `CUSTOMER_DISPUTE`, `MISSING_ORDER`, `DATA_ERROR`, `OTHER` |

Nhãn tiếng Việt nằm ở cột `label`. Giao diện hiển thị nhãn, không hiển thị mã.

### Tham số cài đặt (`settings.settings`)

Danh sách khoá được khai báo trong mã (kiểu dữ liệu, giới hạn, mặc định). Cơ sở dữ liệu chỉ giữ giá trị.

| Khoá | Mặc định | Dùng ở |
|---|---|---|
| `geofence.default_radius_m` | 200 | BR-10 |
| `odometer.deviation_pct` | 15 | BR-14 |
| `sync.clock_skew_min` | 10 | BR-17 |
| `sync.pending_warn_min` | 30 | Tab 5 |
| `driver.history_days` | 7 | BR-19 |
| `driver.min_app_version` | `1.0.0` | Đ-03 |
| `fleet.reminder_days` | `[30, 15, 7]` | BR-21 |
| `edit.approval_threshold_pct` | 10 | BR-22 |
| `shift.auto_close_idle_h` | 2 | BR-27 |
| `dispatch.unseen_alert_min` | 15 | BR-29 |
| `dispatch.not_accepted_alert_min`, `dispatch.not_started_alert_min`, `dispatch.late_alert_min` | 60, 15, 30 | BR-29 (Đ-74) |
| `kpi.on_time_tolerance_min` | 15 | Chỉ số đúng khung giờ |
| `kpi.target_evidence_pct`, `kpi.target_km_valid_pct`, `kpi.target_backfill_max_pct`, `kpi.target_device_position_pct` | 98, 95, 5, 90 | Mục tiêu trên báo cáo RPT-03 (Đ-73) |
| `tracking.poll_interval_s` | 30 | TRK-02 |
| `tracking.stale_alert_min` | 10 | TRK-02 |
| `statement.photo_link_days` | 90 | RPT-01 |
| `settlement.default_period_type` | `MONTH` | Đơn không có hợp đồng (mới) |
| `settlement.default_assignment_rule` | `LAST_DELIVERY_DONE` | Đơn không có hợp đồng (mới) |
| `retention.photo_months` | 24 | Tab 3 (mới, trước đây viết trong chữ) |
| `retention.location_months` | 12 | Tab 3 (mới, trước đây viết trong chữ) |
| `dispatch.return_auto_attach` | `false` | Đ-17 |
| `sos.oncall_user_ids` | `[]` | Đ-19 |
| `sos.hotline` | (trống, bắt buộc nhập trước khi vận hành) | Đ-19 |
| `sos.escalate_after_min` | 5 | Đ-19 |
| `business_day.cutoff_time` | `"04:00"` | BR-23, RPT-03 (Đ-48) |
| `dispatch.max_customers_per_trip` | 2 | BR-09 (Đ-48) |
| `paperwork.on_time_days` | 1 | Chỉ số chứng từ (Đ-48) |
| `shift.types` | xem Đ-48; kiểu `OBJECT_LIST`: 1..6 phần tử `{code, start HH:mm, end HH:mm, breakMinutes 0..480}`, mã duy nhất | RPT-03 (Đ-48) |
| `order.recurring_lead_days` | 1 | ORD-06 (Đ-49) |
| `tracking_link.expire_days` | 7 | TRK-04 (Đ-47) |

Các ngưỡng bảo mật (chặn một địa chỉ sau 5 lần sai và khoá tài khoản sau 50 lần sai trong 15 phút (Đ-72), 20 lần đăng nhập mỗi phút mỗi IP, phiên web 8 giờ, phiên tài xế 30 ngày) **không** nằm trong bảng này mà là cấu hình môi trường. Lý do: đây là kiểm soát bảo mật, không phải tham số nghiệp vụ, và không nên để ai hạ được qua giao diện quản trị.

## Đ-13. DDL `shared`, `identity`, `settings`, `notification`

```sql
create table shared.companies (
  id uuid primary key default uuidv7(),
  code text not null unique, name text not null, tax_code text,
  created_at timestamptz not null default now(), updated_at timestamptz not null default now(),
  version bigint not null default 0
);
create table shared.branches (
  <cột chung>,
  code text not null, name text not null, address_text text,
  archived_at timestamptz,
  unique (company_id, code)
);

create table identity.users (
  <cột chung>,
  phone text not null unique,            -- E.164 (+84…); duy nhất toàn hệ thống vì đăng nhập không chọn công ty
  full_name text not null,
  password_hash text not null,           -- Argon2id
  must_change_password boolean not null default true,
  status text not null default 'ACTIVE' check (status in ('ACTIVE','DISABLED')),
  failed_login_count smallint not null default 0,
  locked_until timestamptz,              -- khoá tạm sau nhiều lần sai; lưu ở DB để không phụ thuộc tiến trình
  last_login_at timestamptz
);
create table identity.permissions (      -- danh mục toàn hệ thống, R__
  code text primary key, module text not null, description text not null
);
create table identity.roles (
  <cột chung>,
  code text not null, name text not null, is_system boolean not null default false,
  archived_at timestamptz,               -- danh mục: lưu trữ, không xoá (Đ-23)
  unique (company_id, code)
);
-- gán quyền cho vai trò và gán vai trò cho người: lưu ở identity.casbin_rule (Đ-23, ADR-21);
-- không có bảng role_permissions, user_roles
create table identity.user_branches (    -- không có dòng nào = thấy mọi chi nhánh
  user_id uuid not null references identity.users(id),
  branch_id uuid not null,
  company_id uuid not null,
  primary key (user_id, branch_id)
);
-- phiên theo thiết bị để quản trị xem và thu hồi (tab 7). Bảng kỹ thuật, dọn sau 90 ngày
create table identity.user_sessions (
  session_hash text primary key,         -- SHA-256 (hex) của mã phiên; bản đầu tên session_primary_id và giữ mã thật (Đ-72)
                                         -- (chống session fixation), còn PRIMARY_ID thì giữ nguyên
  company_id uuid not null,
  user_id uuid not null references identity.users(id),
  client text not null check (client in ('WEB','DRIVER_PWA')),
  device_id uuid, device_name text, ip inet, user_agent text,
  created_at timestamptz not null default now(),
  last_seen_at timestamptz not null default now(),  -- cập nhật tối đa 5 phút một lần
  revoked_at timestamptz, revoked_by uuid
);

create table settings.settings (
  <cột chung>,
  key text not null, value jsonb not null,
  unique (company_id, key)
);
create table settings.reason_codes (
  <cột chung>,
  group_code text not null check (group_code in
    ('ORDER_EDIT','CANCEL','RESCHEDULE','FAILED','REJECT','ISSUE','SKIP','INCIDENT','BACKFILL','EDIT','REOPEN')),
  code text not null, label text not null,
  requires_photo boolean not null default false,
  requires_note boolean not null default false,
  sort_order smallint not null default 0,
  archived_at timestamptz,
  unique (company_id, group_code, code)
);

create table notification.notifications (
  id uuid primary key default uuidv7(), company_id uuid not null,
  user_id uuid not null,
  type text not null,                    -- TRIP_DISPATCHED, TRIP_REJECTED, SOS_RAISED…
  priority text not null default 'NORMAL' check (priority in ('NORMAL','HIGH','CRITICAL')),
  title text not null,                   -- không chứa dữ liệu cá nhân, như thông báo đẩy
  ref_type text, ref_id uuid,
  created_at timestamptz not null default now(), read_at timestamptz
);
create index ix_notifications_unread on notification.notifications (user_id, created_at desc) where read_at is null;
```

Chốt thêm:
- **Giới hạn số lần gọi:** tab 7 chọn Bucket4j. Nếu Bucket4j giữ bộ đếm trong bộ nhớ thì trái nguyên tắc 6 của tab 1 (không giữ trạng thái trong tiến trình), và khi lên mức C có hai máy chủ thì mỗi máy đếm riêng. Chốt: dùng module PostgreSQL của Bucket4j, bộ đếm nằm ở bảng `shared.rate_limit_buckets` (cấu trúc theo thư viện), và thêm bảng này vào danh sách `tms_app` được `DELETE` ở Đ-09. Đây là thêm thư viện chứ không thêm hạ tầng, nên chỉ cần ghi lý do trong PR, không cần ADR.
- **Migration `R__` cho dữ liệu khởi tạo:** tab 3 ghi "upsert". Chốt rõ hai cách:
  - `upsert` (ghi đè) cho danh mục do hệ thống sở hữu: `identity.permissions`, bảng quy tắc hạng GPLX.
  - `insert … on conflict do nothing` (chỉ thêm khi chưa có) cho dữ liệu quản trị sửa được: vai trò mặc định và tập quyền của chúng (các dòng `p` trong `identity.casbin_rule`; cách ghi dòng `p` xem Đ-32), `settings.settings`, `settings.reason_codes`, `fleet.compliance_document_types`.
  
  Nếu dùng ghi đè cho nhóm thứ hai thì mỗi lần sửa file `R__`, Flyway chạy lại và xoá mất thay đổi của quản trị.

## Đ-14. DDL `masterdata`, `fleet` và quy tắc hạng GPLX

### Hạng GPLX phải xét theo khối lượng của xe

**Vênh:** MDM-01 cho mỗi loại xe một cột "hạng bằng lái yêu cầu", và BR-08 so hạng của tài xế với cột đó. Làm vậy không đúng luật:
- GPLX cấp từ 01/01/2025 (15 hạng, Luật 36/2024/QH15 Điều 57) phân hạng theo **khối lượng toàn bộ theo thiết kế**. Ví dụ hạng C1 dùng cho xe tải có khối lượng toàn bộ trên 3.500 kg đến 7.500 kg.
- GPLX cấp trước ngày đó (B2, C, FC…) vẫn dùng đến hết hạn (Điều 89), nhưng phạm vi lại tính theo **trọng tải** (ví dụ B2 cho xe tải trọng tải dưới 3.500 kg).
- Cùng một xe có thể cần C1 với người có bằng mới, nhưng chỉ cần B2 với người có bằng cũ. Không có một "hạng yêu cầu" duy nhất cho mỗi loại xe.

**Chốt:**
- Bỏ cột "hạng bằng yêu cầu" khỏi loại xe.
- Lưu cả **tải trọng** và **khối lượng toàn bộ** cho loại xe, và cho phép từng xe ghi đè theo giấy đăng kiểm.
- Thay cách so hạng bằng bảng quy tắc `fleet.license_class_rules`. BR-08 đạt khi tài xế có ít nhất một GPLX còn hạn mọi ngày của chuyến, và một hạng trên GPLX đó có quy tắc khớp với xe:
  - khớp loại xe;
  - khớp khối lượng, theo đúng cơ sở mà quy tắc dùng (khối lượng toàn bộ hoặc trọng tải);
  - nếu chuyến có rơ-moóc thì quy tắc phải cho phép kéo rơ-moóc hoặc sơ mi rơ-moóc đó.
- Xe thiếu số liệu khối lượng mà quy tắc cần thì **chặn**, mã lý do `MISSING_VEHICLE_WEIGHT`. Chặn vì đây là kiểm tra an toàn: thiếu dữ liệu thì không coi là đạt.
- Giao diện vẫn hiện "hạng cần có" cho từng xe, nhưng giá trị này được **tính** từ bảng quy tắc, không nhập tay.
- **Dữ liệu quy tắc** viết trong migration `R__` của đợt 1. Mỗi dòng phải có `legal_ref`. Trước khi phát hành phải đối chiếu **nguyên văn** Điều 57 và Điều 89 Luật 36/2024/QH15, cùng các luật sửa đổi (có bài báo nói luật sửa đổi năm 2025 cho nâng hạng D1, D2, D lên CE từ 01/07/2026). Bảng có `effective_from`/`effective_to`, nên khi luật đổi chỉ cần thêm dòng, không sửa mã.

```sql
create table fleet.license_class_rules (  -- danh mục toàn hệ thống, R__ ghi đè
  id uuid primary key default uuidv7(),
  license_class text not null,            -- B, C1, C, BE, C1E, CE (luật mới); B2, C, FB2, FC (cũ)
  scheme text not null check (scheme in ('LEGACY_2017','LAW_2024')),
  vehicle_kind text not null check (vehicle_kind in ('TRUCK','TRACTOR')),
  weight_basis text not null check (weight_basis in ('GROSS','PAYLOAD')),
  min_weight_kg numeric(12,2),            -- khoảng (min, max]; null = không giới hạn
  max_weight_kg numeric(12,2),
  max_trailer_gross_kg numeric(12,2),     -- rơ-moóc kéo theo được phép; null = chỉ tới 750 kg
  allows_semi_trailer boolean not null default false,
  legal_ref text not null,                -- vd. 'Luật 36/2024/QH15, Điều 57'
  effective_from date not null, effective_to date
);
-- ví dụ một dòng đã có nguồn xác nhận:
-- ('C1','LAW_2024','TRUCK','GROSS', 3500, 7500, null, false, 'Luật 36/2024/QH15, Điều 57', '2025-01-01', null)
```

GPLX của tài xế là một `compliance_documents` có `doc_type = 'DRIVER_LICENSE'`, có `license_classes` và `license_scheme` (đã thêm vào DDL ở Đ-05). Vì GPLX đã lưu ở đó nên `fleet.drivers` không lưu lại hạng hay hạn.

### `fleet` được gọi `identity`

**Vênh:** tab 2 ghi tài xế "liên kết 1–1 với tài khoản người dùng". Nhưng theo bảng phụ thuộc ở tab 1, `fleet` chỉ được gọi `masterdata` và `settings`. Như vậy `fleet` muốn hiện họ tên và số điện thoại tài xế thì phải chép lại dữ liệu cá nhân từ `identity`, trái nguyên tắc "thu ít nhất" của tab 7.

**Chốt:** thêm `identity` vào danh sách phân hệ mà `fleet` được gọi trực tiếp, **chỉ để đọc** qua `IdentityApi` (họ tên, số điện thoại, tài khoản còn hoạt động không). `identity` không gọi `fleet`, nên không tạo vòng phụ thuộc. Họ tên và số điện thoại chỉ lưu ở `identity.users`. Bảng phân hệ đầy đủ sau rà soát ở Đ-24.

### DDL `masterdata`

```sql
create table masterdata.customers (
  <cột chung>,
  code text not null, name text not null, tax_code text,
  contact_name text, contact_phone text, contact_email text,
  billing_address_text text,
  -- yêu cầu bằng chứng (BR-12)
  pickup_min_photos smallint not null default 0,
  delivery_min_photos smallint not null default 1,
  signature_required boolean not null default false,
  document_photo_required boolean not null default false,
  recipient_name_required boolean not null default true,
  -- chứng từ gốc (BR-20)
  paperwork_required boolean not null default false,
  paperwork_return_required boolean not null default false,
  pallet_return_required boolean not null default false,  -- thu hồi vỏ pallet ở việc giao (BR-33, Đ-50)
  no_share boolean not null default false,     -- "không ghép chung" (BR-09)
  photo_retention_months smallint,             -- null = retention.photo_months
  archived_at timestamptz,
  unique (company_id, code)
);

create table masterdata.parties (
  <cột chung>,
  customer_id uuid not null references masterdata.customers(id),
  code text, name text not null,
  kind text not null check (kind in ('WAREHOUSE','FACTORY','DEALER','STORE','PORT','OTHER')),
  contact_name text, contact_phone text,
  archived_at timestamptz
);

create table masterdata.locations (
  <cột chung>,
  party_id uuid references masterdata.parties(id),  -- null: địa điểm dùng chung (cảng, kho trong khu công nghiệp)
  name text not null, address_text text not null,
  geo geography(Point,4326) not null,          -- toạ độ cổng do điều phối ghim và xác nhận
  geofence_radius_m int check (geofence_radius_m between 20 and 2000),  -- null = geofence.default_radius_m
  receiving_hours jsonb,                        -- [{"dow":[1,2,3,4,5,6],"from":"07:00","to":"17:00"}]; chỉ hiển thị
  contact_name text, contact_phone text, access_note text,
  geocode_provider text, geocoded_at timestamptz,
  archived_at timestamptz
);
create index ix_locations_geo on masterdata.locations using gist (geo);

create table masterdata.contracts (
  <cột chung>,
  customer_id uuid not null references masterdata.customers(id),
  code text not null,
  valid_from date not null, valid_to date,
  period_type text not null default 'MONTH' check (period_type in ('WEEK','SEMI_MONTH','MONTH')),
  period_anchor_day smallint not null default 1,
    -- MONTH: ngày bắt đầu kỳ, 1–28 (vd. 26 = kỳ từ 26 đến 25 tháng sau)
    -- WEEK: thứ bắt đầu, 1 = Thứ Hai … 7 = Chủ nhật
    -- SEMI_MONTH: không dùng (kỳ 1–15 và 16–cuối tháng)
  assignment_rule text not null default 'LAST_DELIVERY_DONE' check (assignment_rule in
    ('LAST_DELIVERY_DONE','FIRST_PICKUP_DONE','PAPERWORK_RECEIVED')),
  statement_template text not null default 'STANDARD',  -- mã lớp StatementTemplate (tối đa 2 ở giai đoạn 1)
  file_keys text[] not null default '{}',
  notes text, archived_at timestamptz,
  unique (company_id, code),
  check (valid_to is null or valid_from <= valid_to)
);

create table masterdata.vehicle_types (
  <cột chung>,
  code text not null, name text not null,
  kind text not null check (kind in ('TRUCK','TRACTOR','TRAILER')),
  payload_kg numeric(12,2),            -- tải trọng chở hàng (BR-07); null với đầu kéo
  gross_weight_kg numeric(12,2),       -- khối lượng toàn bộ theo thiết kế (quy tắc GPLX)
  volume_m3 numeric(12,3), pallet_capacity smallint,
  inner_length_m numeric(5,2), inner_width_m numeric(5,2), inner_height_m numeric(5,2),
  body_type text check (body_type in
    ('CLOSED','CANVAS','OPEN','REFRIGERATED','FLATBED','CONTAINER_CHASSIS','OTHER')),
  equipment text[] not null default '{}',  -- TAIL_LIFT (bửng nâng), CRANE (cẩu)
  archived_at timestamptz,
  unique (company_id, code)
);

create table masterdata.carriers (
  <cột chung>,
  code text not null, name text not null, tax_code text,
  contact_name text, contact_phone text,
  archived_at timestamptz,
  unique (company_id, code)
);
create table masterdata.carrier_vehicles (   -- gợi ý khi lập chuyến thuê ngoài; chuyến vẫn chép biển số dạng chữ
  <cột chung>,
  carrier_id uuid not null references masterdata.carriers(id),
  plate text not null, plate_normalized text not null,
  vehicle_type_id uuid references masterdata.vehicle_types(id),
  archived_at timestamptz
);
create table masterdata.carrier_drivers (
  <cột chung>,
  carrier_id uuid not null references masterdata.carriers(id),
  full_name text not null, phone text,
  archived_at timestamptz
);
```

Ghi chú về hợp đồng:
- Ba quy tắc xếp kỳ lấy đúng ba lựa chọn ở câu 40 của bảng khảo sát.
- `SEMI_MONTH` và `period_anchor_day` là phần mình **thêm** (không có trong PDF). Lý do: ở các công ty logistics Việt Nam, kỳ nửa tháng và kỳ chốt theo ngày cắt (ví dụ 26 → 25) rất phổ biến. Thêm ngay từ đầu rẻ hơn nhiều so với migration lại khi đã có kỳ đã chốt.
- Quy tắc `PAPERWORK_RECEIVED` dùng sự kiện `PaperworkStatusChanged`, sự kiện này đã có trong tab 4.

### DDL `fleet`

```sql
create table fleet.drivers (
  <cột chung>,
  branch_id uuid,
  user_id uuid not null unique,         -- identity.users; họ tên, SĐT đọc qua IdentityApi
  employee_code text,
  status text not null default 'ACTIVE' check (status in ('ACTIVE','SUSPENDED')),
  status_note text,
  default_vehicle_id uuid,
  archived_at timestamptz
);

create table fleet.driver_leaves (       -- ngày nghỉ (Đ-16)
  <cột chung>,
  driver_id uuid not null references fleet.drivers(id),
  from_date date not null, to_date date not null,
  note text,
  check (from_date <= to_date)
);

create table fleet.vehicles (
  <cột chung>,
  branch_id uuid,
  plate text not null, plate_normalized text not null,
  kind text not null check (kind in ('TRUCK','TRACTOR','TRAILER')),
  vehicle_type_id uuid not null,        -- masterdata.vehicle_types
  ownership text not null default 'OWNED' check (ownership in ('OWNED','LEASED')),
  payload_kg numeric(12,2), gross_weight_kg numeric(12,2),  -- theo đăng kiểm; null = lấy theo loại xe
  default_driver_id uuid references fleet.drivers(id),
  availability text not null default 'AVAILABLE' check (availability in ('AVAILABLE','MAINTENANCE','SUSPENDED')),
  availability_note text,
  archived_at timestamptz,
  unique (company_id, plate_normalized)
);

create table fleet.compliance_document_types (
  <cột chung>,
  code text not null,
  owner_type text not null check (owner_type in ('VEHICLE','DRIVER')),
  name text not null,
  has_expiry boolean not null default true,
  blocks_assignment boolean not null default true,  -- hết hạn thì chặn gán (BR-07, BR-08)
  applies_to_kinds text[] not null default '{}',     -- rỗng = mọi loại xe
  archived_at timestamptz,
  unique (company_id, code)
);
```

Loại giấy tờ mặc định (chỉ thêm khi chưa có, quản trị sửa được). Danh sách lấy từ MDM-02, MDM-03 và câu 47 của khảo sát.

| Mã | Của | Có hạn | Chặn khi hết hạn |
|---|---|---|---|
| `REGISTRATION` (giấy đăng ký xe) | Xe | Không | – |
| `INSPECTION` (đăng kiểm) | Xe | Có | Có |
| `BADGE` (phù hiệu xe tải) | Xe (trừ rơ-moóc) | Có | Có |
| `MANDATORY_INSURANCE` (bảo hiểm TNDS bắt buộc) | Xe | Có | Có |
| `HULL_INSURANCE` (bảo hiểm vật chất xe) | Xe | Có | Không (chỉ nhắc) |
| `ACCESS_PERMIT` (giấy phép, thẻ ra vào) | Xe | Có | Không (chỉ nhắc; ràng buộc theo địa điểm là DSP-08, giai đoạn 2) |
| `DRIVER_LICENSE` (GPLX) | Tài xế | Có | Có |

Với chuyến đầu kéo kéo rơ-moóc, BR-07 lấy tải trọng, thể tích, kiểu thùng của **rơ-moóc**; giấy tờ thì xét cả đầu kéo lẫn rơ-moóc.

## Đ-15. BR-22: không tự duyệt lần sửa của chính mình

**Vênh:** BR-25 cấm người đề nghị mở lại kỳ tự duyệt, nhưng BR-22 (sửa số liệu vượt ngưỡng) không nói gì. Một người có thể giữ nhiều vai trò (mục 5.2 kế hoạch), nên điều phối kiêm kế toán có thể tự sửa rồi tự duyệt số liệu đối soát.

**Chốt (quyết định ngày 2026-11-26):** người duyệt phải khác người đề nghị sửa.
- Kiểm ở use case: trả 403 `FORBIDDEN`, giống BR-25.
- Kiểm thêm ở DB bằng ràng buộc `check (decided_by <> created_by)` trên `dispatch.corrections` (đã thêm ở Đ-05).
- Việc cần xử lý `EDIT_APPROVAL` không được giao cho chính người đề nghị.
- Kiểm thử: `BR22_blocksSelfApproval` và `BR22_allowsApprovalByAnotherAccountant`.

## Đ-16. Tài xế đang nghỉ

**Vênh:** kế hoạch có trạng thái tài xế "nghỉ", nhưng BR-08 chỉ chặn tài xế "tạm ngưng", còn DDL thì chưa có chỗ ghi ngày nghỉ.

**Chốt (quyết định ngày 2026-11-26):**
- "Nghỉ" là **khoảng ngày** lưu ở `fleet.driver_leaves`, không phải trạng thái cố định. `drivers.status` chỉ còn `ACTIVE` và `SUSPENDED`. Quyền `fleet.status` cho phép thêm và sửa ngày nghỉ.
- Thêm một trường hợp cảnh báo vào **BR-09**: có ngày nào của chuyến (theo giờ Việt Nam, từ `planned_start_at` đến `planned_end_at`) trùng ngày nghỉ của tài xế thì cảnh báo, mã `DRIVER_ON_LEAVE`. Không chặn, vì tài xế có thể đi làm bù hoặc đổi ca. Lần xác nhận lưu ở `dispatch.trip_assignments`.
- BR-08 vẫn chỉ chặn `SUSPENDED`.
- Kiểm thử: `BR09_warnsDriverOnLeave` và `BR09_noLeaveWarningOutsideLeaveDays`.

## Đ-17. Hàng còn trên xe

**Vênh:** BR-06 chỉ nói "điều phối chọn tạo đơn trả hàng hoặc lượt giao lại". Tài liệu chưa nói hàng đang nằm trên xe được ghi nhận thế nào trong ba trường hợp: giao thất bại (`TASK_FAILED`), bị từ chối một phần (`PARTIAL_REJECT`, cả `SHORT` khi hàng thiếu vẫn còn trên xe), và đơn bị huỷ muộn sau khi xe đã lấy hàng (BR-04).

**Chốt (quyết định ngày 2026-11-26): hỗ trợ cả hai cách.**
- Mỗi trường hợp trên sinh một việc cần xử lý (`STOP_ISSUE` hoặc theo BR-04).
- Trên việc đó điều phối có ba nút:
  1. **Trả về trên chuyến này.** Hệ thống tạo đơn `RETURN` có `return_of_order_id` trỏ về đơn gốc.
     - Việc lấy của đơn trả được tạo ở **chính điểm dừng vừa xảy ra ngoại lệ**, ở trạng thái `DONE` ngay. Nó dẫn tới sự kiện của tài xế làm phát sinh ngoại lệ, vì hàng đã ở trên xe.
     - Việc giao được thêm vào chuyến đang chạy thành một điểm dừng mới. Điểm giao mặc định là nơi lấy của đơn gốc; điều phối đổi được.
     - Thay đổi đi xuống tài xế như mọi thay đổi khác (`TripChanged`); tài xế bấm "Đã xem" (`CHANGE_ACKNOWLEDGED`).
     - Số lượng: giao thất bại hoặc huỷ muộn thì lấy toàn bộ phần đã lấy; từ chối một phần hoặc giao thiếu thì lấy phần chênh `expected_qty − actual_qty` từ `stop_issue_items`.
     - Không kiểm BR-07 cho điểm này, vì hàng đã ở trên xe và tải không tăng.
  2. **Giao lại.** Theo BR-05: tạo `OrderPoint` mới cùng đơn, `attempt_no + 1`. Việc gán vào chuyến làm như đơn thường.
  3. **Tạo đơn trả thủ công.** Mở biểu mẫu ORD-04, điền sẵn từ đơn gốc; điều phối tự gán vào chuyến bất kỳ. Việc lấy là việc bình thường, tài xế phải làm đủ các mốc.
- Tham số `dispatch.return_auto_attach` (mặc định `false`):
  - Bật thì hệ thống **tự làm cách 1** ngay khi nhận sự kiện, việc cần xử lý vẫn được tạo để điều phối xem lại.
  - Nếu sau đó điều phối đổi sang cách 2 hoặc 3, đơn trả tự tạo được huỷ (huỷ thường) và điểm dừng thêm vào bị bỏ (`CANCELLED`).
- Dữ kiện phát sinh `RETURN` (tab 2, "Hàng hoàn") tính cho mọi đơn có `return_of_order_id`, dù tạo theo cách nào.
- Thêm vào tab 4: `POST /work-items/{id}/resolve-return` với `mode = ATTACH_TO_TRIP | REDELIVER | MANUAL`, quyền `workitem.handle`.
- Cách 1 do **`dispatch` điều phối trong một giao dịch**:
  - gọi `OrderApi` để tạo đơn trả (`dispatch` được gọi `order`), và `order` phát `OrderCreated` như mọi đơn;
  - tự thêm việc lấy đã `DONE` (có `origin_event_id` trỏ về sự kiện tài xế gốc, Đ-24) và điểm giao mới vào chuyến.
  
  Không cần sự kiện riêng, vì `order` không biết gì về chuyến.
- Kiểm thử:
  - `BR06_attachReturnCreatesDonePickupAtSameStop`
  - `BR06_attachReturnUsesShortfallQty`
  - `BR06_autoAttachWhenSettingEnabled`
  - `BR06_switchFromAutoAttachCancelsDraftReturn`
  - `BR04_lateCancelAfterPickupOffersReturn`

## Đ-18. Giấy vận tải ở giai đoạn 1

**Vênh:** giấy vận tải (DOC-02) xếp ở giai đoạn 2. Nhưng theo nguồn tra cứu, khi chở hàng tài xế phải mang giấy vận tải bằng văn bản giấy, **hoặc** có thiết bị truy cập phần mềm thể hiện nội dung giấy vận tải. Nghị định 158/2024 lại vừa được sửa bởi Nghị định 218/2026. Nếu chờ tới giai đoạn 2 thì công ty phải giữ song song quy trình giấy, đúng lúc đang muốn bỏ.

**Chốt (quyết định ngày 2026-11-26):**
- **Ứng dụng tài xế** có màn hình "Giấy vận tải" chỉ đọc cho mỗi chuyến xe công ty. Màn hình dựng từ dữ liệu chuyến đã lưu trên máy, nên **xem được khi mất sóng**. Mở được từ chi tiết chuyến kể từ trạng thái `ACCEPTED`. Thuộc DRV-02, làm ở Đợt 2.
- **Web điều phối** in được giấy vận tải PDF cho mọi chuyến, kể cả xe thuê ngoài. Với xe thuê ngoài thì giấy vận tải trước hết là trách nhiệm của nhà xe, PDF chỉ để hỗ trợ. Thuộc DSP-01, làm ở Đợt 6 cùng ADR-17.
- Không tính là chức năng mới, nên vẫn giữ con số 40. DOC-02 ở giai đoạn 2 thu hẹp lại còn: ký số, lưu trữ theo quy định, kết nối cơ quan quản lý nếu có yêu cầu.
- Bổ sung dữ liệu còn thiếu:
  - `ordering.orders.cargo_description text`: tên, loại hàng. Hiện đơn chỉ có tổng số và dòng hàng tuỳ chọn, không có mô tả hàng.
  - `shared.companies`: thêm `transport_license_no text` (số giấy phép kinh doanh vận tải), `address_text text`, `phone text`.
  - Mỗi lần thay đổi chuyến làm nội dung giấy vận tải thay đổi (xe, tài xế, điểm) thì số phiên bản giấy vận tải tăng lên. Số này in trên PDF và hiện trên app, để khi bị kiểm tra biết đang xem bản nào.
- **Trường bắt buộc chưa chốt.** Danh sách dự kiến:
  - đơn vị kinh doanh vận tải (tên, số giấy phép);
  - biển số xe và rơ-moóc;
  - họ tên lái xe;
  - người thuê vận tải;
  - số hợp đồng nếu có;
  - hành trình: điểm đầu, các điểm dừng, điểm cuối;
  - loại và khối lượng hàng;
  - thời gian dự kiến.

  Danh sách này **phải đối chiếu nguyên văn** Nghị định 158/2024/NĐ-CP đã sửa bởi Nghị định 218/2026/NĐ-CP trước M1, kể cả yêu cầu xác nhận hoặc chữ ký (nếu có). Mẫu hiển thị đặt trong `packages/domain`, không viết cứng trong giao diện, để đổi được khi văn bản đổi.
- Thêm vào luồng Playwright số 3: tài xế mở giấy vận tải khi đang ở chế độ máy bay.

## Đ-19. SOS ngoài giờ điều phối

**Vênh:** tab 4 và tab 5 chỉ đẩy SOS tới điều phối. Với chuyến đêm hoặc liên tỉnh, SOS lúc không có điều phối trực sẽ không ai nhận. Tài liệu cũng chưa nói tài xế làm gì khi bấm SOS lúc đang mất sóng.

**Chốt (quyết định ngày 2026-11-26):**
- Khi có `SosRaised`, `notification` đẩy Web Push (urgency high, TTL 5 phút) tới:
  - mọi người có quyền `workitem.handle`;
  - **cộng** danh sách trực `sos.oncall_user_ids` (tham số cài đặt; quản trị đổi theo lịch trực).
- **Leo thang:**
  - Việc nền chạy mỗi phút, **nằm ở `dispatch`** (chủ của `work_items`, Đ-24). Một SOS chưa có người nhận (`assignee_user_id` trống và còn `OPEN`) sau `sos.escalate_after_min` phút (mặc định 5) thì `dispatch` phát `SosEscalated`. `notification` đẩy lại cho danh sách trên, và đẩy thêm cho mọi người có quyền mới `sos.escalation` (mặc định gán cho vai trò `DIRECTOR`).
  - Chỉ leo thang một lần; nhật ký thao tác ghi `SOS_ESCALATED`.
  - Quyền nhận người, không nhận theo tên vai trò, đúng quy ước của tab 7.
- **Ứng dụng tài xế:**
  - Số `sos.hotline` được tải về qua `/driver/bootstrap` và lưu trên máy.
  - Gửi SOS xong, ứng dụng luôn hiện nút lớn "Gọi trực ngay" (`tel:`).
  - Nếu **mất sóng** lúc bấm SOS, sự kiện vẫn vào hàng chờ như mọi sự kiện khác. Màn hình báo rõ "Chưa gửi được – hãy gọi số trực" và hiện nút gọi ngay, không chờ đồng bộ.
- Trước khi vận hành chính thức phải nhập `sos.hotline`. Kiểm tra sau triển khai (tab 8) cảnh báo nếu tham số này còn trống.
- Kiểm thử:
  - `SOS_notifiesHandlersAndOnCall`
  - `SOS_escalatesOnceAfterTimeout`
  - `SOS_noEscalationWhenAssigned`
  - Một ca Vitest cho trường hợp ứng dụng bấm SOS khi đang ngoại tuyến.

## Đ-20. Phân quyền bằng jCasbin

**Thay đổi:** tab 7 và AGENTS.md (tab 9) quy định kiểm quyền bằng `@PreAuthorize("hasAuthority('…')")`. Theo quyết định của chủ dự án và [ADR-18](adr/ADR-18-phan-quyen-jcasbin.md), từ nay:
- Spring Security chỉ lo xác thực.
- **jCasbin** quyết định quyền chức năng.
- Use case đánh dấu bằng `@RequiresPermission(Permission.X)`.
- Việc nền chạy dưới `Actor.system()` và chỉ gọi use case `@SystemOnly`. `SYSTEM` không phải vai trò trong Casbin (Đ-25).

**Giữ nguyên:**
- Danh mục 32 mã quyền (tab 7 và Đ-11, gồm `sos.escalation`) và cách gán mặc định ở Đ-11.
- Kiểm ở tầng use case, theo mã quyền, không theo tên vai trò.
- 403 khi thiếu quyền, 404 khi tài xế truy cập chuyến không phải của mình.
- ~~Bảng `identity.roles`, `role_permissions`, `user_roles` là nguồn dữ liệu duy nhất; Casbin đọc qua adapter chỉ đọc.~~ Đã thay bởi Đ-23: nguồn dữ liệu duy nhất là `identity.casbin_rule`, ghi qua JDBC adapter. *(Adapter thay ở ADR-25, Đ-32.)*

**Thêm:**
- Bốn loại đánh dấu use case (`@RequiresPermission`, `@AuthenticatedOnly`, `@PublicEndpoint`, `@SystemOnly`), xem Đ-25.
- Nạp lại chính sách sau commit và chia sẻ qua watcher Redis, xem Đ-23. Không dùng sự kiện `AuthorizationPolicyChanged`.
- Trường `x-permission` cho mỗi API trong `openapi.yaml`.

Chi tiết cách dựng và kiểm thử ở mục 3 của [báo cáo công nghệ](bao-cao-cong-nghe.md).

## Đ-21. Maven và giao diện build tĩnh

**Thay đổi:** theo quyết định của chủ dự án và [ADR-19](adr/ADR-19-maven-va-giao-dien-tinh.md):
- Máy chủ build bằng **Maven** (Spring Boot thuần, `./mvnw`, một module), không dùng Gradle.
- Giữ **Spring Modulith**.
- Giao diện là **SPA React build tĩnh** bằng Vite, Caddy phục vụ. Không render phía máy chủ, không nhúng vào JAR.

**Các chỗ phải sửa trong đặc tả:**

| Tab | Chỗ | Cũ | Mới |
|---|---|---|---|
| 8 | CI khi mở pull request, bước 1 | `./gradlew build` | `./mvnw -B verify` (Surefire + Failsafe, Modulith verify, ArchUnit, `spotless:check`, JaCoCo, sinh `openapi.yaml`) |
| 8 | Merge vào `main`, bước 1 | Build ảnh Docker | `./mvnw -B -DskipTests package` rồi `docker buildx` chép JAR vào ảnh `amazoncorretto:25-al2023-headless` |
| 9 | Cấu trúc repo | `backend/ # Gradle (Kotlin DSL), Spring Boot` | `backend/ # Maven (pom.xml, mvnw), Spring Boot, một module` |
| 9 | Cấu trúc repo | `frontend/ # pnpm workspace` | `frontend/ # pnpm workspace; mỗi app build ra file tĩnh (dist/), Caddy phục vụ` |
| 9 | AGENTS.md, mục "Lệnh" | `./gradlew build`, `./gradlew bootRun` | `./mvnw verify`, `./mvnw spring-boot:run` |
| 9 | AGENTS.md, "Kiểm tra trước khi xong" | `./gradlew build && pnpm -r lint typecheck test` | `./mvnw verify && pnpm -r lint typecheck test` |
| 9 | Bảo mật | Dependabot cho Gradle | Dependabot cho Maven |
| 10 | Đợt 0 | (không nêu công cụ build) | Khởi tạo bằng Spring Initializr với Maven, Java 25, Spring Boot 4.1; thêm Modulith, jCasbin, Spotless, JaCoCo, Failsafe |
| 1 | Bảng "Công nghệ đã chọn", dòng Giao diện | React, Vite, antd | Ghi rõ: SPA build tĩnh, không render phía máy chủ |

Không đổi: Java 25, Spring Boot 4.1, Spring Modulith 2.1, toàn bộ kiến trúc phân hệ, React 19 + Vite 8 + antd 6, PWA, Caddy, Docker Compose.

## Đ-22. Redis làm cache và kênh tin

**Thay đổi:** theo quyết định của chủ dự án và [ADR-20](adr/ADR-20-redis-cache-va-kenh-tin.md), Redis là **cache chính** và **kênh tin giữa các máy chủ**:
- kênh `tms:{env}:authz:policy-changed` cho watcher Casbin;
- kênh `tms:{env}:sse` để phát tin SSE.

Redis không giữ dữ liệu cần bền: phiên, khoá việc, outbox, giới hạn gọi và chính sách quyền vẫn ở PostgreSQL. Danh sách cache và quy tắc ở mục 2.7 của [báo cáo công nghệ](bao-cao-cong-nghe.md).

**Các chỗ phải sửa trong đặc tả:**

| Tab | Chỗ | Cũ | Mới |
|---|---|---|---|
| 1 | Ngân sách bộ nhớ mức A | Dự phòng ~0,8 GB | Thêm dòng "Redis, `maxmemory 128mb`, ~0,15 GB"; dự phòng còn ~0,65 GB |
| 1 | Nguyên tắc 6 "Không trạng thái trong tiến trình" | Phiên, khoá việc, sự kiện ở PostgreSQL | Giữ nguyên; thêm câu: "Cache và tin giữa các máy chủ đi qua Redis; Redis không lưu xuống đĩa và có thể xoá bất cứ lúc nào" |
| 4 | Cập nhật trực tiếp, mức C | Các máy chia sẻ tin qua `LISTEN/NOTIFY` | Các máy chia sẻ tin qua Redis pub/sub `tms:{env}:sse` (dùng ngay từ mức A) |
| 8 | Container trên máy chủ | caddy, app, db | Thêm `redis` (mạng nội bộ, `requirepass` từ SSM, `--maxmemory 128mb --maxmemory-policy allkeys-lru --save "" --appendonly no`) |
| 8 | SSM Parameter Store | Mật khẩu DB, VAPID, khoá API | Thêm `/tms/{env}/redis/password`; ứng dụng nhận `REDIS_URL` |
| 8 | Cảnh báo | – | Thêm: "Redis không kết nối được > 5 phút", mức Cao |
| 8 | Nâng cấp mức A → C | RDS, ALB | Thêm: Redis chuyển sang Amazon ElastiCache (Valkey hoặc Redis OSS), đổi `REDIS_URL` |
| 9 | Kiểm thử tích hợp | Testcontainers PostGIS | Thêm container Redis |

## Đ-23. Casbin: JDBC adapter và watcher Redis

**Thay đổi:** theo quyết định của chủ dự án và [ADR-21](adr/ADR-21-casbin-jdbc-va-watcher-redis.md):
- Casbin lưu chính sách bằng **JDBC adapter** trên bảng `identity.casbin_rule`. Bảng này là nguồn dữ liệu duy nhất cho gán quyền. *(Adapter của thư viện thay bằng adapter tự viết: ADR-25, Đ-32.)*
- Thay đổi được chia sẻ giữa các máy chủ bằng **watcher Redis**, kèm cơ chế bù so phiên bản chính sách mỗi 60 giây.
- Phần "nơi lưu" của Đ-20 và ADR-18 được thay bởi mục này.

**DDL** (thay hai bảng `role_permissions`, `user_roles` ở Đ-13):

```sql
-- bảng chuẩn của Casbin (bảng của thư viện, không có <cột chung>)
create table identity.casbin_rule (
  id bigint generated always as identity primary key,
  ptype varchar(100) not null,     -- 'p' (vai trò → quyền) hoặc 'g' (người → vai trò)
  v0 varchar(100), v1 varchar(100), v2 varchar(100),
  v3 varchar(100), v4 varchar(100), v5 varchar(100)
);
-- p: v0 = role_code, v1 = company_id, v2 = permission_code
-- g: v0 = user_id,   v1 = role_code,  v2 = company_id
create unique index uq_casbin_rule on identity.casbin_rule (ptype, v0, v1, v2, v3, v4, v5) nulls not distinct;
create index ix_casbin_rule_g_user on identity.casbin_rule (v0) where ptype = 'g';

-- phiên bản chính sách: tăng trong cùng giao dịch mỗi lần đổi quyền; các máy so định kỳ để bù khi mất tin Redis
create table identity.authz_policy_version (
  id smallint primary key default 1 check (id = 1),
  version bigint not null default 0,
  updated_at timestamptz not null default now()
);
```

**Quy tắc:**
- Chỉ use case của `identity` (quyền `user.manage`) được ghi `casbin_rule`. Use case kiểm `role_code` có trong `identity.roles` và `permission_code` có trong `identity.permissions` (vì không có khoá ngoại), ghi nhật ký `AUTHZ_POLICY_CHANGED` với giá trị trước và sau, rồi tăng `authz_policy_version`. Tất cả trong **một giao dịch**.
- Vai trò không bị xoá mà được lưu trữ (`archived_at`), vì `identity.roles` là danh mục. Khi lưu trữ, các dòng `p` và `g` của vai trò bị xoá khỏi `casbin_rule` trong cùng giao dịch, có nhật ký. Vai trò hệ thống (`is_system`) không lưu trữ được.
- Dữ liệu khởi tạo Đ-11 ghi thành các dòng `p` trong `R__`, theo kiểu chỉ thêm khi chưa có (xem Đ-32).
- Kiểm thử bắt buộc: bốn ca nhiều máy chủ ở ADR-21. Thêm `BR30_policyChangeIsAudited`: mỗi thay đổi quyền đều có dòng nhật ký.

---

## Đ-24. Ranh giới phân hệ và luồng sự kiện (rà soát chéo)

**Vênh:** khi đối chiếu từng luồng với bảng "được gọi trực tiếp" ở tab 1, có tám chỗ một phân hệ phải lấy dữ liệu của phân hệ mà nó không được gọi. Viết đúng như tài liệu thì `ApplicationModules.verify()` làm build lỗi; còn "lách" bằng cách JOIN sang bảng khác thì vi phạm quy tắc tab 3.

| # | Chỗ vênh | Chốt |
|---|---|---|
| 1 | `tracking` (tham số chu kỳ hỏi, ngưỡng cảnh báo), `notification` (danh sách trực SOS), `documents`, `identity` cần đọc tham số cài đặt, nhưng không được gọi `settings` | `settings` thành phân hệ nền giống `shared`: **mọi phân hệ được gọi `SettingsApi` để đọc**. `settings` chỉ gọi `shared`, nên không tạo vòng phụ thuộc |
| 2 | `execution` kiểm BR-12 (bằng chứng theo yêu cầu khách) nhưng yêu cầu nằm ở `masterdata.customers`, và `execution` không được gọi `masterdata` | `dispatch` (được gọi `masterdata`) **chép yêu cầu bằng chứng vào từng `StopTask` lúc gửi chuyến** (`DISPATCHED`). `execution` đọc qua `DispatchApi`; `/driver/trips` trả đúng bản này cho tài xế. Hệ quả nghiệp vụ: khách đổi yêu cầu sau khi chuyến đã gửi thì chuyến đó vẫn theo yêu cầu cũ. Như vậy ứng dụng và máy chủ luôn dùng cùng một quy tắc |
| 3 | `documents` cần biết khách có yêu cầu trả chứng từ gốc không (BR-20), nhưng chỉ được gọi `order` | `order` chép `paperwork_return_required` từ khách vào đơn lúc tạo đơn (cùng chỗ đang chép `paperwork_required`) |
| 4 | Nhập bù (`/trips/{id}/backfill-events`) được mô tả là "`dispatch` gọi bộ xử lý của `execution`", nhưng `dispatch` không được gọi `execution` (chỉ có chiều ngược lại) | Endpoint nhập bù **thuộc `execution`** (lớp web của `execution`), đường dẫn giữ nguyên, quyền `trip.backfill`. `execution` gọi `DispatchApi` như với sự kiện tài xế |
| 5 | BR-28: `execution` phải bỏ toạ độ khi tài xế không còn đồng ý, và `tracking` phải ngừng nhận vị trí điện thoại. Cả hai đều không được gọi `identity` | `identity` phát **`ConsentGranted`** (mới) và `ConsentWithdrawn`. `execution` và `tracking` mỗi bên giữ bảng tra cứu đồng ý của riêng mình. Mẫu vị trí điện thoại (`LOCATION_SAMPLES`): `execution` chỉ chuyển tiếp khi tài xế **đang trong ca**, qua sự kiện **`PhoneLocationsRecorded`** (mới); `tracking` ghi nếu còn đồng ý |
| 6 | BR-14 và dữ kiện "km có hàng / km rỗng" cần quãng đường từ thiết bị. Quãng đường nằm ở `tracking` (`VehiclePositionProvider`, `location_points`), nhưng `execution` không được gọi `tracking` | `TripCompleted` mang thêm mốc `arrived_at`/`departed_at` của từng điểm. `tracking` nhận, tính tổng quãng đường và quãng đường từng chặng, rồi phát **`TripDistanceMeasured`** (mới; nếu không có dữ liệu thì mang cờ `distance_unavailable`). `execution` nhận sự kiện này, gắn cờ `odometer_anomaly` (BR-14), tính `LOADED_KM`/`EMPTY_KM`, rồi phát `BillableFactsRecorded` |
| 7 | `tracking` phải "tạo việc cần xử lý `DATA_ANOMALY`" khi xe mất vị trí, nhưng `work_items` thuộc `dispatch` | `tracking` phát **`VehiclePositionStale`** (mới); `dispatch` nhận và tạo việc cần xử lý |
| 8 | Leo thang SOS (Đ-19) cần biết việc cần xử lý đã có người nhận chưa, nhưng `notification` không được gọi `dispatch` | Việc nền leo thang **nằm ở `dispatch`** (chủ của `work_items`); `dispatch` phát **`SosEscalated`** (mới); `notification` đẩy tới người có `sos.escalation` |

Thêm một chỗ không vi phạm ranh giới nhưng đặc tả chưa nói: `/fleet-map` (TRK-01) cần "trạng thái chuyến, điểm kế tiếp", mà dữ liệu này thuộc `dispatch`. **Chốt:** `/fleet-map` chỉ trả vị trí; giao diện ghép với `/dispatch-board` (đã có trên cùng màn hình) theo `vehicleId`. Không thêm phụ thuộc giữa phân hệ.

**Bảng phân hệ được gọi trực tiếp (thay bảng ở tab 1):**

| Phân hệ | Được gọi trực tiếp |
|---|---|
| `shared` | – (mọi phân hệ dùng) |
| `settings` | `shared` (mọi phân hệ được gọi `settings` để đọc) |
| `identity`, `audit` | `shared`, `settings` |
| `notification` | `identity`, `settings` |
| `masterdata` | `settings` |
| `fleet` | `masterdata`, `settings`, `identity` (chỉ đọc, Đ-14) |
| `order` | `masterdata`, `settings` |
| `dispatch` | `order`, `fleet`, `masterdata`, `settings` |
| `execution` | `dispatch`, `settings` |
| `tracking` | `fleet`, `settings` |
| `documents` | `order`, `settings` |
| `settlement` | `masterdata`, `settings` |
| `reporting` | (đọc view) |

**Sự kiện bổ sung (thêm vào bảng sự kiện ở tab 4), cùng với hai sự kiện ở Đ-08:**

| Sự kiện | Phát bởi | Nơi nhận |
|---|---|---|
| `ConsentGranted` | identity | execution, tracking (bảng tra cứu đồng ý) |
| `ConsentWithdrawn` (đã có) | identity | thêm `execution` vào nơi nhận |
| `PhoneLocationsRecorded` | execution | tracking |
| `TripDistanceMeasured` | tracking | execution |
| `VehiclePositionStale` | tracking | dispatch |
| `SosEscalated` | dispatch | notification |

**Nội dung sự kiện cần bổ sung:**
- `StopTaskCompleted`: thêm `status` (`DONE`, `DONE_WITH_ISSUES`, `FAILED`) và `paperworkCollected` (`documents` cần).
- `TripCompleted`: thêm danh sách `stops[{stopId, arrivedAt, departedAt, loadAfterKg}]` (`tracking` cần để tính chặng có hàng và chặng rỗng).

**DDL bổ sung:**

```sql
-- dispatch.stop_tasks: yêu cầu bằng chứng chép lúc gửi chuyến (#2)
required_photos smallint not null default 0,
signature_required boolean not null default false,
document_photo_required boolean not null default false,
recipient_name_required boolean not null default false,
paperwork_collect_required boolean not null default false,
origin_event_id uuid   -- việc lấy tự DONE của đơn trả gắn vào chuyến (Đ-17) trỏ về sự kiện tài xế gốc

-- ordering.orders (#3)
paperwork_return_required boolean not null default false
```

## Đ-25. Đánh dấu quyền cho use case, endpoint công khai, đường dẫn `/p/`

**Vênh 1:** báo cáo công nghệ và ArchUnit chỉ có hai loại đánh dấu (`@RequiresPermission`, `@SystemOnly`). Nhưng tab 4 có:
- endpoint chỉ cần đăng nhập: `/me`, `/me/password`, `/notifications`, và phần **đọc** của `/settings`, `/reason-codes`;
- endpoint công khai: `/auth/login`, đường dẫn ảnh `/p/{code}`;
- endpoint chấp nhận **một trong hai** quyền: `/stream` (`map.view` hoặc `trip.read`).

**Chốt:** bốn loại đánh dấu, mọi use case phải có đúng một loại (ArchUnit kiểm):

| Đánh dấu | Nghĩa | Ví dụ |
|---|---|---|
| `@RequiresPermission(Permission.X)` hoặc `@RequiresPermission(anyOf = {X, Y})` | Casbin kiểm quyền | Hầu hết use case; `/stream` dùng `anyOf = {MAP_VIEW, TRIP_READ}` |
| `@AuthenticatedOnly` | Chỉ cần đăng nhập, không kiểm Casbin | `/me`, đổi mật khẩu, thông báo của mình, đọc tham số và danh mục lý do |
| `@PublicEndpoint` | Không cần đăng nhập; bắt buộc có giới hạn số lần gọi (Bucket4j) | `/auth/login`, `/p/{code}` |
| `@SystemOnly` | Chỉ việc nền và nơi nhận sự kiện (`Actor.system()`); người dùng gọi thì 403 | Tạo việc cần xử lý từ sự kiện, cập nhật dòng bảng kê |

`SYSTEM` **không phải vai trò trong Casbin** và không có dòng nào trong `casbin_rule`. Việc nền chỉ được gọi use case `@SystemOnly`, còn `Actor.system()` gọi use case `@RequiresPermission` thì bị từ chối. Như vậy không cần duy trì một tập quyền riêng cho việc nền, và ma trận kiểm thử chính sách chỉ gồm 5 vai trò × 32 quyền. Câu "Tập quyền của nó ghi trong `R__`" ở Đ-20 bỏ đi.

**Vênh 2:** đường dẫn ảnh trong bảng kê là `/p/{code}` (tab 6), nằm ngoài `/api`. Theo Caddyfile ở tab 8, mọi đường dẫn không phải `/api/*` hay `/driver/*` đều trả về giao diện web điều phối. Như vậy khách bấm link ảnh sẽ nhận trang đăng nhập thay vì ảnh.

**Chốt:** thêm vào Caddyfile, trước khối `handle` cuối:

```
handle /p/* { reverse_proxy app:8080 }
```

`/p/{code}` do `settlement` phục vụ, là `@PublicEndpoint`:
- giới hạn 30 lần mỗi phút mỗi IP;
- mã hết hạn hoặc không tồn tại đều trả 404 giống nhau;
- trả 302 tới URL S3 ký sẵn có hạn 5 phút;
- không ghi IP người xem vào nhật ký nghiệp vụ.

## Đ-26. Endpoint bổ sung (tổng hợp)

Các mục trên thêm endpoint ở nhiều chỗ. Bảng này gom lại để bổ sung danh mục endpoint ở tab 4 trong một lần:

| Phương thức | Đường dẫn | Mục đích | Quyền | Phân hệ | Nguồn |
|---|---|---|---|---|---|
| POST | `/driver/client-logs` | Nhận log từ ứng dụng tài xế | `driver.self` | execution | Đ-10 |
| POST | `/work-items/{id}/resolve-return` | Xử lý hàng còn trên xe (`ATTACH_TO_TRIP`, `REDELIVER`, `MANUAL`) | `workitem.handle` | dispatch | Đ-17 |
| GET, POST, PUT | `/drivers/{id}/leaves` | Ngày nghỉ của tài xế | đọc `fleet.read`; ghi `fleet.status` | fleet | Đ-16 |
| GET, POST, PUT | `/compliance-document-types` | Loại giấy tờ | đọc `fleet.read`; ghi `fleet.write` | fleet | Đ-14 |
| GET | `/trips/{id}/waybill.pdf` | Giấy vận tải PDF | `trip.read` | dispatch | Đ-18 |
| GET | `/exports/{id}` | Trạng thái việc xuất file; khi xong thì trả URL ký sẵn | người tạo việc, hoặc quyền xuất tương ứng | shared | Đ-05 |
| POST | `/trips/{id}/backfill-events` | Nhập bù (đường dẫn như tab 4, nhưng thuộc `execution`) | `trip.backfill` | execution | Đ-24 |
| GET | `/p/{code}` (ngoài `/api`) | Ảnh trong bảng kê | công khai, có giới hạn | settlement | Đ-25 |

Các thay đổi chính sách quyền (gán vai trò, sửa tập quyền) dùng các endpoint đã có ở tab 4 (`/users`, `/roles/{id}/permissions`). Từ Đ-23, các endpoint này ghi vào `identity.casbin_rule`.

## Đ-27. Rà soát lần 3 (2026-11-27): danh tính tài xế giữa phân hệ, cảnh báo khi gán, các chỗ thiếu nhỏ

**Vênh 1. Phân hệ không biết tài xế đang đăng nhập là ai.** Phiên đăng nhập chỉ có `user_id` (`identity`). Chuyến lưu `driver_id` (`fleet.drivers`), và chỉ `fleet` biết `driver_id` ứng với `user_id` nào. Theo bảng phụ thuộc (Đ-24):
- `execution` phục vụ `/driver/trips` và lọc theo BR-19 nhưng không được gọi `fleet`;
- `notification` đẩy chuyến mới tới tài xế, nhưng sự kiện chỉ có `driver_id` và `notification` không được gọi `fleet`;
- `/driver/bootstrap` (thuộc `execution`) trả "hồ sơ" tài xế, mà hồ sơ nằm ở `identity` và `fleet`.

**Chốt** (áp dụng quy tắc "chép lúc xảy ra" của ADR-22, không thêm chiều gọi):
- `dispatch.trips` thêm cột `driver_user_id uuid`. `dispatch` chép từ `fleet` lúc gán tài xế (`dispatch` được gọi `fleet`), và cập nhật khi đổi tài xế.
- `AccessScope` của tài xế lọc theo `driver_user_id = <user_id của phiên>`. `/driver/trips` và kiểm BR-19 không cần gọi `fleet`.
- Các sự kiện chuyến gửi cho `notification` (`TripDispatched`, `TripChanged`, `TripRecalled`, `TripCancelled`) mang thêm `driverUserId`.
- `/driver/bootstrap` **không** trả hồ sơ. Ứng dụng tài xế gọi thêm `/me` (`identity`, `@AuthenticatedOnly`) để lấy họ tên và lưu cùng `meta`. Giao diện ghép như `/fleet-map` với `/dispatch-board` (ADR-22). Trạng thái đồng ý trong bootstrap lấy từ bảng tra cứu đồng ý của `execution` (Đ-24).

```sql
-- dispatch.trips
driver_user_id uuid   -- chép từ fleet.drivers.user_id lúc gán tài xế; null với xe thuê ngoài
```

**Vênh 2. API gán xe không nói cách trả cảnh báo.** BR-09 là cảnh báo cần điều phối xác nhận (`acknowledgedWarnings`), nhưng tab 4 không nói gửi `assign` khi chưa xác nhận thì nhận gì. Tab 4 cũng không liệt kê mã lý do trong `errors[]` của `VEHICLE_NOT_ELIGIBLE` / `DRIVER_NOT_ELIGIBLE`. Riêng `MISSING_VEHICLE_WEIGHT` (Đ-14) không rõ là mã lỗi riêng hay mã lý do.

**Chốt** (đặt tên kỹ thuật theo đúng các điều kiện đã có ở BR-07, BR-08, BR-09; không đổi nghiệp vụ):

| Tình huống | HTTP, `code` | `errors[].code` hoặc `warnings[].code` |
|---|---|---|
| Xe không đạt BR-07 | 422 `VEHICLE_NOT_ELIGIBLE` | `OVER_CAPACITY`, `OVER_VOLUME`, `BODY_TYPE_MISMATCH`, `DOCUMENT_EXPIRED`, `VEHICLE_UNAVAILABLE` |
| Tài xế không đạt BR-08 | 422 `DRIVER_NOT_ELIGIBLE` | `LICENSE_EXPIRED`, `LICENSE_CLASS_MISMATCH`, `MISSING_VEHICLE_WEIGHT`, `DRIVER_SUSPENDED` |
| Có cảnh báo BR-09 chưa nằm trong `acknowledgedWarnings` | 409 `WARNINGS_NOT_ACKNOWLEDGED`, không ghi gì | `SCHEDULE_OVERLAP`, `NO_SHARE_CUSTOMER`, `OVER_PALLET_CAPACITY`, `DRIVER_ON_LEAVE` |

- `MISSING_VEHICLE_WEIGHT` là **mã lý do** trong `errors[]` của `DRIVER_NOT_ELIGIBLE`, không phải mã lỗi riêng.
- Giao diện hiện cảnh báo, điều phối bấm xác nhận, rồi gửi lại `assign` kèm `acknowledgedWarnings`. `GET /trips/{id}/eligible-vehicles` và `eligible-drivers` trả sẵn cả `reasons[]` (chặn) lẫn `warnings[]` để giao diện hiện trước.

**Vênh 3. Các chỗ thiếu nhỏ:**
- Tab 3 trỏ DDL `shared.code_counters` sang Đ-05/Đ-13, nhưng chưa có DDL. Đã bổ sung ở Đ-05 (`company_id, prefix, yymm, last_value`, khoá chính ghép).
- Tab 1 ghi `execution` sở hữu DRV-01–DRV-09, nhưng DRV-03 (dẫn đường) chỉ là đường dẫn mở Google Maps ở giao diện, không có mã máy chủ (tab 10). Sửa tab 1.
- Báo cáo công nghệ ghi DRV-02 thuộc `dispatch`, trong khi tab 10 ghi `execution`. Chốt: endpoint `/driver/trips` thuộc `execution`, đọc qua `DispatchApi`.
- Sơ đồ ER ở tab 3 ghi "12 bảng" nhưng vẽ 11 bảng. Sửa thành 11.

## Đ-28. Vòng phụ thuộc giữa phân hệ do nghe sự kiện (ADR-24)

**Vênh:** bảng phụ thuộc ở Đ-24 chỉ tính lời gọi trực tiếp. Nhưng Spring Modulith tính cả việc nghe sự kiện là phụ thuộc (`EVENT_LISTENER`), và `ApplicationModules.verify()` cấm vòng phụ thuộc giữa phân hệ. Cộng chiều gọi ở tab 1 với chiều nghe ở bảng sự kiện tab 4 thì có 18 vòng. Sáu vòng hai phân hệ:

| Vòng | Vì sao |
|---|---|
| `dispatch` ↔ `order` | `dispatch` gọi `OrderApi`; `order` nghe `StopTaskCompleted` |
| `dispatch` ↔ `execution` | `execution` gọi `DispatchApi`; `dispatch` nghe `StopIssueReported`, `IncidentReported`, `SosRaised`, `SyncConflictDetected`, `DataAnomalyDetected` |
| `dispatch` ↔ `tracking` | `tracking` nghe `TripCompleted`; `dispatch` nghe `VehiclePositionStale` |
| `execution` ↔ `tracking` | `execution` nghe `TripDistanceMeasured`; `tracking` nghe `PhoneLocationsRecorded` |
| `dispatch` ↔ `settlement` | `settlement` nghe sự kiện chuyến; `dispatch` nghe `PeriodClosed` |
| `order` ↔ `settlement` | `settlement` nghe `OrderCompleted`; `order` nghe `PeriodClosed` |

Còn 12 vòng dài hơn ghép từ các cạnh trên, ví dụ `documents` → `order` → `settlement` → `documents`.

**Chốt (chủ dự án chọn, ADR-24):**
- Mọi sự kiện đi giữa phân hệ là record thuần trong `vn.anlogistics.tms.shared.events.<phân hệ phát>`. Bên nghe chỉ phụ thuộc `shared`, nên chiều nghe không còn tạo phụ thuộc giữa các phân hệ nghiệp vụ. Đồ thị chỉ còn lời gọi trực tiếp ở tab 1, và đồ thị này không có vòng.
- ArchUnit kiểm chỉ phân hệ chủ mới được tạo và phát sự kiện thuộc `shared.events.<phân hệ đó>`.
- Mỗi phân hệ chỉ còn `<Module>Api.java` là phần công khai. Không còn package `events/` trong từng phân hệ.
- Bảng phụ thuộc (Đ-24) và bảng sự kiện (tab 4) giữ nguyên nội dung.

## Đ-29. Rà soát lần 4 (2026-11-27): trạng thái đơn, ràng buộc liệt kê, thời hạn lưu toạ độ, các chỗ thiếu nhỏ

**Vênh 1. `order` không có dữ liệu để tính trạng thái đơn.** Bảng trạng thái đơn (tab 2) cần biết từng điểm đã thuộc chuyến chưa, chuyến đã chạy chưa, việc đã kết thúc thế nào. Nhưng `order` không được gọi `dispatch`, và chỉ nghe `StopTaskCompleted` (lúc việc kết thúc). Vì vậy `order` không phân biệt được `UNASSIGNED`, `ASSIGNED`, `PICKING_UP`. Cột `order_points.status` có trong DDL nhưng chưa có danh sách giá trị.

**Chốt** (theo ADR-22, ADR-24; không đổi nghiệp vụ):
- `dispatch` phát sự kiện mới **`StopTaskChanged`** mỗi khi một việc tại điểm thay đổi: được tạo trên chuyến, bỏ khỏi chuyến, chuyển sang chuyến khác, huỷ, kết thúc, hoặc chuyến chứa nó bắt đầu, bị huỷ. Sự kiện mang `orderId`, `orderPointId`, `stopTaskId`, `tripId`, `taskStatus`, `tripStatus`.
- `order` nghe `StopTaskChanged`, chép vào `order_points.status` và `order_points.trip_id`, rồi tính lại trạng thái đơn. `order` không cần nghe `StopTaskCompleted` nữa; sự kiện này vẫn dành cho `documents` và `settlement`.
- `order_points.status`: `UNPLANNED` (chưa thuộc chuyến), `PLANNED` (thuộc chuyến chưa chạy), `IN_PROGRESS` (chuyến đã chạy, việc chưa kết thúc), `DONE`, `DONE_WITH_ISSUES`, `FAILED`, `CANCELLED`. Việc bị chuyển xe (`TRANSFERRED`) không tạo giá trị riêng: việc mới trên chuyến mới phát `StopTaskChanged` và điểm về `PLANNED`.

**Vênh 2. Thiếu `CHECK` cho các cột liệt kê.** Quy ước ở tab 3 là liệt kê dùng `text` + `CHECK`, nhưng `orders.status`, `order_points.status`, `trips.status`, `stop_tasks.status` và `driver_events.type` chưa có. Đã thêm vào DDL ở tab 3, giá trị lấy từ tab 2 và tab 5. `LOCATION_SAMPLES` không nằm trong danh sách của `driver_events`, vì tab 5 ghi sự kiện này không lưu ở đó (chuyển thẳng sang `tracking`).

**Vênh 3. Toạ độ tại thao tác bị giữ mãi.** Tab 7 quy định vị trí điện thoại giữ 12 tháng. Nhưng `driver_events.geo` và `proofs.geo` nằm trong hai bảng chỉ ghi thêm, không bao giờ xoá, nên toạ độ bị giữ mãi.

**Chốt (chủ dự án chọn ngày 2026-11-27):**
- Toạ độ tại thao tác là một phần bằng chứng giao hàng, giữ **cùng hạn với ảnh: 24 tháng** (`retention.photo_months`).
- Toạ độ chuyển sang bảng mới `execution.event_locations`, phân vùng theo tháng, xoá phân vùng quá hạn. `driver_events` và `proofs` bỏ cột `geo`, nên vẫn không bao giờ bị sửa. Toạ độ của ảnh là toạ độ của sự kiện sinh ra ảnh.
- Hai hàm `SECURITY DEFINER` mới: `execution.ensure_event_location_partitions(months_ahead int)` và `execution.drop_event_location_partition(month date)`, cùng cách với `tracking` ở Đ-09. Hàm xoá chỉ chạy với tháng cũ hơn `retention.photo_months`.
- Toạ độ in trên ảnh vẫn theo ảnh (24 tháng).
- Vị trí điện thoại liên tục (`LOCATION_SAMPLES`, `tracking.location_points` nguồn `PHONE`) vẫn giữ 12 tháng.

```sql
create table execution.event_locations (
  event_id uuid not null, company_id uuid not null,
  device_time timestamptz not null,
  geo geography(Point,4326) not null, accuracy_m real,
  primary key (event_id, device_time)
) partition by range (device_time);
```

**Vênh 4. Các chỗ thiếu nhỏ:**
- `execution` cần tìm ca đang mở và ghi sự kiện theo người đăng nhập, nhưng `shifts` và `driver_events` chỉ có `driver_id` (thuộc `fleet`). Thêm `driver_user_id` vào cả hai, cùng lý do với Đ-27.
- `/audit-log` chỉ nhận `audit.read`, nên Kế toán (chỉ có `audit.read.settlement`, tab 7) không gọi được. Chốt: `@RequiresPermission(anyOf = {AUDIT_READ, AUDIT_READ_SETTLEMENT})`; chỉ có quyền thứ hai thì `AccessScope` lọc theo `entity_type` thuộc phần đối soát (Đ-11).
- `/exports/{id}` ghi quyền là "người tạo việc, hoặc quyền xuất tương ứng", không khớp loại đánh dấu nào (ADR-23). Chốt: `@AuthenticatedOnly`; use case kiểm người tạo hoặc quyền xuất, sai thì 404.
- Tab 2 ghi điểm `SKIPPED` "quay lại thì về `EN_ROUTE`", nhưng không có sự kiện nào gây ra chuyển trạng thái đó. Chốt: nhận `STOP_ARRIVED` cho điểm `SKIPPED` thì điểm sang `ARRIVED`.
- Ngân sách bộ nhớ ở tab 1: các thành phần cộng lại khoảng 3,15 GB, còn dự phòng 0,65 GB tính trên khoảng 3,8 GB hệ điều hành thấy được (không phải 4 GB). Ghi rõ ở tab 1.

## Đ-30. Quyết định Đợt 0 khi dựng khung repo (2026-11-28)

### Nhánh chính: giữ `master`

**Vênh:** tab 9 (Git) và tab 8 (CI/CD) ghi trunk-based từ `main`, nhưng repo trên GitHub đã có nhánh chính `master`.

**Chốt (chủ dự án chọn ngày 2026-11-28):** giữ `master`. CI (`.github/workflows/pr.yml`) chạy cho pull request vào `master`; mọi chỗ trong tài liệu ghi `main` đổi thành `master`.

| Tab | Chỗ | Cũ | Mới |
|---|---|---|---|
| 9 | Git và pull request | nhánh ngắn từ `main` | nhánh ngắn từ `master` |
| 8 | Quy trình CI/CD | Nhánh `main` luôn triển khai được; Khi merge vào `main` | `master` |
| báo cáo công nghệ | § 2.6 | Merge vào `main` | Merge vào `master` |

### Ảnh Redis: `redis:8`

**Vênh:** ADR-20 và tab 8 để ngỏ việc chọn ảnh `redis` hay `valkey` ở Đợt 0.

**Chốt (chủ dự án chọn ngày 2026-11-28):** dùng ảnh chính thức `redis:8`, ghim bản cụ thể (`redis:8.12.0` lúc chốt) trong `infra/compose.local.yaml` và Testcontainers; `compose.yaml` trên EC2 (P03) ghim cùng bản. Mã ứng dụng chỉ dùng giao thức Redis, nên về sau đổi sang Valkey (hoặc ElastiCache ở mức C) chỉ là đổi ảnh. Không cần ADR mới: ADR-20 đã để quyết định này cho Đợt 0; đã thêm dòng Lịch sử vào ADR-20 và bỏ dòng ADR-20 khỏi "Việc còn mở" ở tab 11.

### Giả lập S3 cục bộ: RustFS thay MinIO

**Vênh:** tab 8 (môi trường `local`) và tab 9 (kiểm thử tích hợp) dùng MinIO thay S3; tab 6 ghi "LocalStack hoặc MinIO". Ngày 2026-11-28, Docker Hub API trả 404 cho `minio/minio` và `minio/mc`: MinIO đã ngừng phát hành ảnh Docker cộng đồng, nên không ghim được ảnh nào còn được vá.

**Chốt (chủ dự án chọn ngày 2026-11-28):**
- Dùng **RustFS** (`rustfs/rustfs`, giấy phép Apache-2.0, API tương thích S3) cho `infra/compose.local.yaml` và cho Testcontainers (chạy bằng `GenericContainer`).
- Ảnh ghim `rustfs/rustfs:1.0.7`; bucket tạo sẵn bằng `amazon/aws-cli`.
- Bucket cục bộ: `tms-local-proofs` và `tms-local-static`, ứng với `…-proofs` và `…-static` trên AWS (ADR-10). Không tạo `backups` vì pgBackRest chỉ chạy trên AWS.
- Ứng dụng nhận cấu hình qua biến `S3_ENDPOINT`, `S3_REGION`, `S3_ACCESS_KEY`, `S3_SECRET_KEY`, `S3_BUCKET_PROOFS`, `S3_BUCKET_STATIC`. P05 (`FileStorage`) đọc các biến này.
- Đây là công cụ phát triển, không phải hạ tầng chạy thật, nên không cần ADR mới. Môi trường AWS vẫn dùng S3.

Plan P00 cũ có ghi bucket `exports`, nhưng tài liệu không có căn cứ cho bucket này. File xuất (tab 6, `shared.export_jobs`) lưu ở bucket nào vẫn chưa chốt; câu hỏi đã chuyển vào điểm chặn của P08.

| Tab | Chỗ | Cũ | Mới |
|---|---|---|---|
| 6 | Kiểm thử tích hợp | LocalStack hoặc MinIO trong Testcontainers | RustFS trong Testcontainers |
| 8 | Môi trường `local` | PostGIS, Redis, MinIO thay S3 | PostGIS, Redis, RustFS thay S3 |
| 9 | Chiến lược kiểm thử, dòng use case | Testcontainers PostGIS, Redis, MinIO | Testcontainers PostGIS, Redis, RustFS |
| báo cáo công nghệ | § 2.5 Tích hợp | MinIO hoặc LocalStack | RustFS |

### Lệnh kiểm giao diện: `pnpm verify`

**Vênh:** tab 8 (CI bước 2), báo cáo công nghệ § 2.6, ADR-19, AGENTS.md và CLAUDE.md ghi `pnpm -r lint typecheck test build`. Thử trên pnpm 12.23 ngày 2026-11-28: pnpm chỉ chạy script `lint` và truyền `typecheck test build` vào làm đối số của `lint`. Ba script còn lại không chạy.

**Chốt (chủ dự án chọn ngày 2026-11-28):** `frontend/package.json` có script `verify` chạy lần lượt `pnpm -r lint && pnpm -r typecheck && pnpm -r test && pnpm -r build`. Mọi chỗ ghi lệnh kiểm giao diện đổi thành `cd frontend && pnpm verify`, giống `./mvnw verify` ở máy chủ. ADR-19 giữ nguyên quyết định; bảng lệnh của nó có thêm một dòng ghi chú.

| Chỗ | Cũ | Mới |
|---|---|---|
| Tab 8, CI khi mở PR, bước 2 | `pnpm -r lint typecheck test build` | `pnpm verify` |
| Báo cáo công nghệ § 2.6 | `pnpm -r lint typecheck test build` | `pnpm verify` |
| ADR-19, bảng lệnh | `pnpm -r lint typecheck test` | ghi chú trỏ sang `pnpm verify` |
| AGENTS.md, CLAUDE.md, skill `tms-phase`, `tms-done-check` | `pnpm -r lint typecheck test` | `pnpm verify` |

### ESLint 10 và `@eslint-react`

**Vênh:** plan P00 ghi luật `react/no-danger` của `eslint-plugin-react`. Ngày 2026-11-28, npm đánh dấu ESLint 9 (9.39.5) là "no longer supported", còn `eslint-plugin-react` 7.37.5 mới nhận ESLint tới 9.7, chưa nhận ESLint 10.

**Chốt (agent chọn khi làm P00-T03 ngày 2026-11-28; chủ dự án duyệt qua PR của task):** dùng ESLint 10 cùng `@eslint-react/eslint-plugin`. Luật cấm `dangerouslySetInnerHTML` (tab 9) là `@eslint-react/dom-no-dangerously-set-innerhtml`. Quy ước ở tab 9 không đổi, chỉ đổi tên luật. Thư viện đổi nên ghi lý do trong PR, không cần ADR.

| Chỗ | Cũ | Mới |
|---|---|---|
| `docs/plan/P00-khung-repo.md`, task P00-T03 | `react/no-danger` | `@eslint-react/dom-no-dangerously-set-innerhtml` |
| `docs/plan/chi-tiet/P00-khung-repo.md` | ESLint 9.39.5 + `eslint-plugin-react` | ESLint 10 + `@eslint-react/eslint-plugin` (bản cụ thể ở bảng phiên bản của plan) |

### Chính sách chuỗi cung ứng cho pnpm và Dependabot

**Vênh:** lần CI đầu tiên (2026-11-29) Semgrep `p/typescript` chặn 7 chỗ. Dependabot thiếu `cooldown` ở cả 4 hệ, còn `pnpm-workspace.yaml` thiếu `minimumReleaseAge`, `blockExoticSubdeps` và `trustPolicy`. Tab 7 chỉ ghi "Dependabot cho Maven, npm, Docker", chưa nói tới các thiết lập này.

**Chốt (chủ dự án duyệt sửa ngày 2026-11-29, "sửa luôn"):**
- Dependabot: `cooldown.default-days: 7` cho mọi hệ. Bỏ qua bản major của `@types/node`, vì gói này phải cùng major với Node 22 mà CI và `engines` dùng.
- pnpm: `minimumReleaseAge: 10080` (chỉ cài bản đã phát hành ít nhất 7 ngày), `blockExoticSubdeps: true`, `trustPolicy: no-downgrade`.
- Ngoại lệ duy nhất là `trustPolicyExclude: undici-types@6.21.0`. `@types/node` 22.x bắt buộc `~6.21.0`, mà bản này phát hành trước khi dòng 6.x có provenance. Xem lại khi lên Node 24.
- Bản vá bảo mật khẩn chưa đủ 7 ngày: thêm đúng bản đó vào `minimumReleaseAgeExclude` và ghi lý do trong PR.
- Hệ quả: các bản ghim ở P00 mới hơn 7 ngày được lùi về bản cũ hơn cùng major (vite, antd, ESLint, typescript-eslint, `@eslint-react`, vitest, lefthook, `@types/react`, `@types/node`). lefthook dùng 2.2.1, vì 2.2.2 không có provenance.

| Chỗ | Cũ | Mới |
|---|---|---|
| Tab 7, dòng "Thư viện có lỗ hổng" | Dependabot cho Maven, npm, Docker | Thêm `cooldown` 7 ngày, ba thiết lập pnpm và cách xử lý bản vá khẩn |

## Đ-31. Quyết định khi làm P01 (2026-11-29)

### `Idempotency-Key` không bắt buộc

**Vênh:** tab 4 ghi "`POST` tạo mới nhận header `Idempotency-Key`" nhưng không nói thiếu header thì làm gì. Plan P01 ghi "cùng khoá, khác thân → 422", còn Đ-05 ghi 409 `DUPLICATE`.

**Chốt (chủ dự án chọn ngày 2026-11-29):**
- Header không bắt buộc. Thiếu header thì yêu cầu được xử lý như bình thường, không chống gửi trùng. Giao diện luôn gửi khoá qua `packages/api-client`.
- Khoá phải là UUID; sai định dạng thì `400 MALFORMED_REQUEST`.
- Cùng khoá, khác thân yêu cầu: `409 DUPLICATE`, theo Đ-05. Plan P01 sửa theo.
- Yêu cầu trước còn đang xử lý mà gửi lại cùng khoá: cũng `409 DUPLICATE`.
- Yêu cầu lỗi phía máy chủ (5xx) thì bỏ khoá, để client gửi lại được.
- Áp dụng cho mọi `POST` có header, kiểm bằng một bộ lọc chạy sau Spring Security, nên không cần đánh dấu từng controller.

| Tab | Chỗ | Cũ | Mới |
|---|---|---|---|
| 4 | Quy ước API, dòng Chống gửi trùng | Chỉ nói "nhận header", "trả lại kết quả cũ" | Thêm: không bắt buộc, khoá sai → 400, khác thân → 409 `DUPLICATE` |

### Bảng `shared.processed_events` cho nơi nhận sự kiện idempotent

**Vênh:** tab 4 yêu cầu "mọi nơi nhận phải idempotent: xử lý cùng một `eventId` hai lần cho kết quả như một lần", nhưng không nói làm bằng cách nào. Sự kiện có thể được phát lại (tối đa 10 lần) hoặc gửi trùng.

**Chốt (chủ dự án chọn ngày 2026-11-29):** một bảng kỹ thuật dùng chung cho mọi listener. Listener gọi `ProcessedEvents.firstTime(listener, eventId)` ở đầu, trong giao dịch của chính nó. Lần đầu thì hàm trả `true`; nếu sự kiện đã xử lý thì trả `false` và listener bỏ qua. Listener lỗi thì giao dịch rollback, dấu "đã xử lý" mất theo, nên lần phát lại vẫn chạy.

```sql
create table shared.processed_events (
  listener     text not null,
  event_id     uuid not null,
  processed_at timestamptz not null default now(),
  primary key (listener, event_id)
);
-- bảng kỹ thuật: tms_app được DELETE; dọn sau 30 ngày như event_publication
```

| Tab | Chỗ | Cũ | Mới |
|---|---|---|---|
| 3 | Các bảng còn lại, dòng `shared` | `companies`, …, `code_counters` | thêm `processed_events` (Đ-31) |
| 3 | Khối lượng, phân vùng và thời hạn lưu | – | thêm dòng `shared.processed_events`, 30 ngày |
| 3 | Quyền cơ sở dữ liệu, `tms_app` DELETE | phiên, `shedlock`, `event_publication`, … | thêm `processed_events` |
| 4 | Sự kiện nghiệp vụ, "mọi nơi nhận phải idempotent" | không nói cách làm | trỏ tới `shared.processed_events` (Đ-31) |
| 1 | Việc chạy nền, dọn hằng ngày 03:00 | không có `event_publication`, `processed_events` | thêm cả hai, > 30 ngày |

## Đ-32. Quyết định khi làm P02 (2026-12-01)

### Adapter Casbin tự viết (ADR-25)

**Vênh:** ADR-21, Đ-23 và báo cáo công nghệ § 3.3 ghi dùng JDBC adapter của jCasbin trên `TransactionAwareDataSourceProxy` để ghi cùng giao dịch. Thử ở P02-T01: `jdbc-adapter` 2.13.0 giữ riêng một kết nối và tự `commit()`, nên use case rollback vẫn để lại dòng quyền, không kèm nhật ký.

**Chốt (chủ dự án duyệt ngày 2026-12-01):** theo [ADR-25](adr/ADR-25-casbin-adapter-tu-viet-jdbcclient.md): đọc, ghi `identity.casbin_rule` bằng `JdbcClient`; bỏ thư viện `jdbc-adapter`. Watcher Redis tự viết đúng như ADR-21 đã định.

| Tab | Chỗ | Cũ | Mới |
|---|---|---|---|
| 7 | Quyền, dòng Nơi lưu | "ghi qua JDBC adapter" | "ghi bằng `JdbcClient` (adapter tự viết, ADR-25)" |
| 0, 10 | Công nghệ phân quyền, Đợt 0 | JDBC adapter | adapter tự viết trên `JdbcClient` |
| Báo cáo công nghệ § 3.3 | Nơi lưu, "Kiểm ở Đợt 0" | JDBC adapter của jCasbin | adapter tự viết, ghi kết quả thử |
| 11 | Mục lục, quan hệ ADR, việc còn mở | 24 ADR | thêm ADR-25; ADR-21 thay một phần |
| ADR-21 | Mục Adapter | JDBC adapter của jCasbin | ghi chú "Thay bởi ADR-25" |

### Dữ liệu khởi tạo phân quyền (P02-T02)

**Vênh:** (1) tab 3 ghi vai trò mặc định và dòng `p` dùng `insert … on conflict do nothing`; chạy lại như vậy sẽ thêm lại quyền quản trị đã bỏ. (2) Flyway chạy `R__` theo thứ tự tên, nên file tên `R__identity_…` chạy trước `R__shared_seed_company`: cơ sở dữ liệu trống sẽ không có vai trò nào. (3) Đ-13 có cột `identity.permissions.module` nhưng không nêu giá trị; tab 7 không đặt tên hiển thị của vai trò.

**Chốt (chủ dự án duyệt ngày 2026-12-01):**
- Dòng `p` chỉ ghi cho vai trò vừa được tạo trong lần chạy đó; ghi thì tăng `authz_policy_version`. Thêm quyền mới về sau phải làm cả hai: thêm vào danh sách trong file `R__` (cho cơ sở dữ liệu mới) và viết migration `V` gán cho vai trò đã có, kèm tăng `authz_policy_version`, vì Flyway chạy mọi `V` trước `R__`.
- Dữ liệu khởi tạo phụ thuộc công ty đặt tên bắt đầu bằng `R__zz_`.
- `module` là phân hệ sở hữu endpoint ở tab 4 (`trip.backfill`, `driver.self` thuộc `execution`; `edit.approve`, `sos.escalation` thuộc `dispatch`).
- Tên vai trò: Quản trị, Điều phối, Kế toán, Ban giám đốc, Tài xế.

| Tab | Chỗ | Cũ | Mới |
|---|---|---|---|
| 3 | Migration, dữ liệu khởi tạo | `on conflict do nothing`; không nói thứ tự `R__` | dòng `p` chỉ cho vai trò mới; tiền tố `R__zz_` |
| 7 | Mã vai trò | không có tên hiển thị | thêm tên: Quản trị, Điều phối, Kế toán, Ban giám đốc, Tài xế |

### Nhận biết use case và việc nền (P02-T03a)

**Vênh:** ADR-23 và tab 9 yêu cầu "mỗi use case đúng một đánh dấu quyền" nhưng không nói ArchUnit nhận ra use case bằng cách nào. Nếu coi mọi phương thức `@Transactional` ở `application/` là use case thì cả dịch vụ kỹ thuật chạy trong giao dịch của use case khác cũng phải đánh dấu.

**Chốt (chủ dự án duyệt ngày 2026-12-01):** use case là (1) phương thức `@Scheduled` hoặc `@ApplicationModuleListener`, bắt buộc `@SystemOnly`; (2) phương thức không `private` trong `..application..` thuộc lớp `*UseCase` (public) hoặc mở giao dịch. Ngoại lệ: giao dịch `MANDATORY`, và dịch vụ kỹ thuật của `shared` (khoá chống gửi trùng, mã hiển thị, dấu đã xử lý sự kiện). Việc nền chạy dưới `Actor.system()` khi luồng chưa có ai đăng nhập; người dùng gọi tới thì vẫn là người dùng và bị từ chối. `Actor.system()` không có mã người dùng, nên người dùng có vai trò mang mã `SYSTEM` không được coi là việc nền.

*Câu cuối đoạn trên và đoạn dưới đây bổ sung khi làm, sau `spec-reviewer`; chủ dự án duyệt khi đọc PR của T03a.*

ArchUnit còn chặn các đường đi vòng qua proxy (nơi quyền được kiểm): phương thức có đánh dấu phải là phương thức của lớp, không `private`, `static`, `final`, `abstract` và không bị gọi từ chính lớp đó; không mã nào gọi trực tiếp phương thức việc nền; `web/` chỉ gọi dịch vụ `application/` qua phương thức có đánh dấu, không gọi `@SystemOnly`, không dùng thẳng `infrastructure/` hay JDBC; phương thức public mà lớp `*UseCase` kế thừa cũng phải có đánh dấu.

| Tab | Chỗ | Cũ | Mới |
|---|---|---|---|
| 9 | Quy ước máy chủ, đánh dấu quyền | không nói cách nhận biết use case | trỏ tới Đ-32 |

### Mã lỗi và tên đối tượng khi ghi chính sách (P02-T04a)

**Vênh:** Đ-23 yêu cầu use case ghi chính sách kiểm vai trò và mã quyền tồn tại rồi ghi nhật ký `AUTHZ_POLICY_CHANGED`, nhưng không nói trả lỗi gì và `entity_type` là gì.

**Chốt (chủ dự án duyệt ngày 2026-12-01):**
- Mã quyền không có trong `identity.permissions`: 422 `VALIDATION_FAILED`, `errors[]` có `{field: permissionCodes, code: UNKNOWN_PERMISSION}`. Mã vai trò không có hoặc đã lưu trữ: `{field: roleCodes, code: UNKNOWN_ROLE}`.
- Vai trò hoặc người dùng không thuộc công ty của người gọi, hoặc vai trò đã lưu trữ: 404 `NOT_FOUND`. `version` lệch: 409 `VERSION_CONFLICT`.
- `audit_log.entity_type`: `Role` (đổi tập quyền, giá trị `{permissions: […]}`), `User` (gán vai trò, `{roles: […]}`). Không đổi gì thì không ghi và không tăng phiên bản.

| Tab | Chỗ | Cũ | Mới |
|---|---|---|---|
| 4 | Mã lỗi, dòng 422 | không có mã cho đường ghi chính sách | `UNKNOWN_PERMISSION`, `UNKNOWN_ROLE` |
| 7 | Quyền, dòng Nơi lưu | không nói `entity_type`, mã trả về | `Role`/`User`, 404, 409 |

### Đồng bộ chính sách giữa các máy chủ (P02-T04b)

**Vênh:** (1) tab 1 yêu cầu việc nền dùng ShedLock để chỉ chạy một nơi, nhưng việc so phiên bản chính sách phải chạy ở từng máy. (2) `RedisMessageListenerContainer.start()` của Spring Data Redis ném lỗi khi Redis không chạy lúc khởi động, trong khi ADR-20 yêu cầu mất Redis thì ứng dụng vẫn chạy đúng.

**Chốt (chủ dự án duyệt cùng plan ngày 2026-12-01):** việc so phiên bản chạy trên mọi máy, chu kỳ `tms.authz.version-check-interval` (mặc định 60 giây).

**Bổ sung khi làm (chủ dự án duyệt khi đọc PR của T04b):** đăng ký kênh Redis chạy ở luồng nền, thử lại mỗi 5 giây cho tới khi được. Việc so phiên bản đặt lịch kiểu `fixedRate` để không xếp hàng sau việc nền khác (với virtual threads, mọi việc `fixedDelay` dùng chung một luồng lịch); truy vấn chính sách có giới hạn 5 giây.

| Tab | Chỗ | Cũ | Mới |
|---|---|---|---|
| 1 | Việc chạy nền, dòng so phiên bản | mọi việc nền dùng ShedLock | việc này chạy trên mọi máy, không ShedLock |

### Kiểm thử ma trận quyền (P02-T05)

Chủ dự án duyệt cùng plan ngày 2026-12-01: `PermissionMatrixTest` không cần cơ sở dữ liệu, đọc khối `grants` trong `R__zz_identity_default_roles.sql` và so 5 × 32 ô với `authz/permission-matrix.yaml` (chép tay từ bảng tab 7); `IdentitySeedIT` so thêm dữ liệu trong cơ sở dữ liệu với cùng file.

### `x-permission` và tra cứu nhật ký (P02-T06a)

**Vênh:** tab 4 yêu cầu mỗi API công bố quyền qua `x-permission` nhưng không nêu định dạng và cách lấy; `GET /audit-log` chỉ ghi "lọc theo đối tượng, người, thời gian"; tab 3 không có chỉ mục cho `audit.audit_log`.

**Chốt (chủ dự án duyệt cùng plan ngày 2026-12-01):** định dạng, tham số và trường trả về như tab 4; controller khai use case bằng `@UseCaseEndpoint`, springdoc đọc đánh dấu của use case đó, ArchUnit kiểm controller gọi đúng use case đã khai. Không trả `ip`, `userAgent`, tên người (phân hệ `audit` không được gọi `identity`; giao diện ghép sau). Ba chỉ mục cho nhật ký.

| Tab | Chỗ | Cũ | Mới |
|---|---|---|---|
| 3 | Chỉ mục cần có ngay từ đầu | không có chỉ mục nhật ký | ba chỉ mục của `audit.audit_log` |
| 4 | Quy ước API, dòng Xác thực; `/audit-log`; Mã lỗi | không nêu định dạng, tham số | định dạng `x-permission`, tham số và trường; `INVALID_RANGE`, `OUT_OF_RANGE`; `entityType` chỉ gồm chữ, tối đa 64 ký tự |

### Kiểm thử quyền mọi endpoint (P02-T06b)

Chủ dự án duyệt cùng plan ngày 2026-12-01: `EndpointPermissionIT` đọc `/v3/api-docs` của ứng dụng đang chạy (cùng nội dung `OpenApiExportIT` ghi ra `api/openapi.yaml`, không phụ thuộc thứ tự chạy IT; CI vẫn chặn khi file trong repo lệch). Endpoint thiếu `x-permission`, hoặc nhận thân yêu cầu mà chưa có mẫu thân trong kiểm thử, làm kiểm thử lỗi. Không đổi tab đặc tả.

## Đ-33. Quyết định khi làm P03 (2026-12-02)

Chủ dự án duyệt cùng plan `docs/plan/chi-tiet/P03-ha-tang-aws-cicd.md` ngày 2026-12-02.

### Hai kho ECR (P03-T01a)

**Vênh:** tab 8 § Tài nguyên AWS ghi một repository `tms-app`, nhưng `compose.yaml` cùng tab dùng ảnh `${ECR}/tms-postgres:18-3.6`.

**Chốt:** hai repository. `tms-app` giữ 20 ảnh, tag là mã commit, không ghi đè. `tms-postgres` (PostGIS + pgBackRest) giữ 10 ảnh, tag `18-3.6-<mã băm thư mục infra/postgres>`, không ghi đè: dựng lại một tag cố định ở mỗi lần merge sẽ làm `docker compose pull` thay container cơ sở dữ liệu dù không đổi gì. Hai kho, nhà cung cấp OIDC và hosted zone dùng chung cho hai môi trường (gốc Terraform `infra/terraform/global/`, tag `env = shared`), vì `production` triển khai đúng ảnh `staging` đã chạy.

| Tab | Chỗ | Cũ | Mới |
|---|---|---|---|
| 8 | Tài nguyên AWS, dòng ECR | một repository `tms-app`, giữ 20 ảnh | hai repository `tms-app`, `tms-postgres` |

### Bộ nhớ `staging` (P03-T01b)

**Vênh:** tab 8 cho `staging` chạy t4g.small (2 GB) "cùng cấu trúc" với chính thức, nhưng tham số PostgreSQL và Java ở tab 8 tính cho t4g.medium (`shared_buffers=1GB`, `-Xmx768m`).

**Chốt:** giữ t4g.small. Bộ nhớ đi qua biến Terraform, ghi vào SSM dưới `/tms/{env}/config/`: mặc định đúng tab 8; `staging` đặt `shared_buffers=256MB`, `-Xmx512m`, Redis `maxmemory 64mb`, và `bootstrap.sh` thêm 2 GB swap. Đo ở lần `apply` đầu; nếu thiếu bộ nhớ thì nâng `staging` lên t4g.medium (thêm khoảng 9 USD mỗi tháng).

| Tab | Chỗ | Cũ | Mới |
|---|---|---|---|
| 8 | Môi trường, dòng `staging` | cùng cấu trúc với chính thức | cùng cấu trúc, tham số bộ nhớ thấp hơn đặt qua biến |

### Log container và snapshot (P03-T01c)

**Vênh 1:** tab 8 ghi CloudWatch agent đẩy log lên CloudWatch Logs. Agent chỉ đọc được log container qua `json-file` (mọi container trộn một luồng, khó đặt bộ lọc số đo) hoặc `journald` (hỗ trợ mới, bản trong kho AL2023 có thể cũ hơn).

**Chốt:** log container đi bằng log driver `awslogs` của Docker, chế độ `non-blocking`, mỗi dịch vụ một log group, giữ 30 ngày. CloudWatch agent chỉ gửi số đo bộ nhớ và đĩa.

**Vênh 2:** tab 8 gộp snapshot hằng ngày và snapshot trước triển khai vào Data Lifecycle Manager, nhưng DLM chỉ tạo theo lịch và chỉ xoá bản do chính nó tạo.

**Chốt:** DLM chụp lúc 01:00 giờ Việt Nam (18:00 UTC), giữ 14 bản. `deploy-prod` chụp trước khi triển khai, gắn tag `Snapshot=pre-deploy`, và tự xoá bản cũ, giữ 14. Vai trò triển khai chỉ xoá được snapshot mang tag đó của đúng môi trường.

| Tab | Chỗ | Cũ | Mới |
|---|---|---|---|
| 8 | Tài nguyên AWS, dòng CloudWatch | log group 30 ngày | mỗi dịch vụ một log group |
| 8 | Sao lưu, dòng Snapshot ổ đĩa | DLM làm cả hai | DLM hằng ngày; `deploy-prod` chụp và dọn bản trước triển khai |
| 8 | Giám sát, đoạn log | CloudWatch agent đẩy log | log driver `awslogs` đẩy log |

### S3, ngân sách, vai trò khôi phục thử (P03-T01c)

**Docs im lặng**, plan đề xuất và chủ dự án duyệt:

- Bucket `…-proofs` có CORS `PUT`, `GET` từ tên miền hệ thống, vì ảnh được tải thẳng lên bằng URL ký sẵn (tab 5).
- "Người dùng IAM thường không có quyền xoá" bản sao lưu: chính sách bucket `Deny s3:DeleteObject*` khi `aws:PrincipalType = User`, phiên bản cũ giữ 30 ngày. Mức này không chặn được root, phiên IAM Identity Center hay quản trị viên tự gỡ chính sách.
- Gói phát hành nằm ở `…-static/releases/`, riêng tư. Vai trò máy bị `Deny` ghi và xoá ở đó, vì `production` chạy đúng gói lấy từ bucket `staging`.
- Một ngân sách cho cả tài khoản (không lọc theo tag), mặc định 75 USD, tính trước khi trừ credit; Budgets gửi email trực tiếp, không qua SNS.
- Mỗi môi trường có vai trò `tms-{env}-restore-check` cho máy khôi phục thử: chỉ đọc kho sao lưu, kéo ảnh `tms-postgres`, không đọc được tham số bí mật.

| Tab | Chỗ | Cũ | Mới |
|---|---|---|---|
| 8 | Tài nguyên AWS, dòng S3 và AWS Budgets | không nói CORS proofs, `releases/`, cách chặn xoá, cách đặt ngân sách | như trên |

### `compose.yaml` và `Caddyfile` (P03-T02a)

**Vênh 1:** tab 8 gắn `pgdata:/var/lib/postgresql/data`. Ảnh PostgreSQL 18 giữ dữ liệu ở `/var/lib/postgresql/18/docker`, nên gắn như vậy dữ liệu sẽ nằm trong volume ẩn danh.

**Chốt:** gắn `pgdata:/var/lib/postgresql`, như `compose.local.yaml`.

**Vênh 2:** tab 7 chỉ cho CSP có nguồn của hệ thống và bucket bản đồ, nhưng ảnh được tải thẳng lên bucket `…-proofs` (tab 5), và antd (CSS-in-JS) chèn thẻ `<style>`.

**Chốt:** `connect-src` và `img-src` có thêm bucket `…-proofs`. `script-src 'self'`, không `unsafe-inline`. Riêng `style-src` giữ `'unsafe-inline'` cho tới khi P06 chuyển sang nonce hoặc CSS tách.

**Docs im lặng:** Caddy cho `/actuator/health` ra ngoài (health check Route 53 cần), mọi đường `/actuator/*` khác trả 404. Nhật ký Caddy (truy cập và lỗi) bỏ header, che mã ảnh `/p/{code}` và chuỗi truy vấn. PostgreSQL không ghi câu lệnh và giá trị tham số vào log. Container `app` nhận `.env` nhưng hai mật khẩu siêu người dùng và chỉ đọc bị đặt rỗng. Đường `/driver` được chuyển sang `/driver/`, tiền tố được bỏ trước khi tìm file. Caddy chỉ nói HTTP/1.1 và HTTP/2 vì chỉ mở cổng TCP. Mỗi container có `mem_limit` làm trần (db 1536 MB, app 1280 MB, redis 192 MB, caddy 128 MB), như nhau ở hai môi trường. `/actuator/health` công khai và chưa giới hạn số lần gọi.

| Tab | Chỗ | Cũ | Mới |
|---|---|---|---|
| 7 | Bảo mật ứng dụng, dòng header | CSP chỉ nguồn hệ thống và bucket bản đồ | thêm bucket ảnh; `style-src` tạm `unsafe-inline` |
| 7 | Lộ thông tin, Endpoint công khai | `/actuator/health` chỉ kiểm tra nội bộ | công khai cho Route 53 |
| 8 | `compose.yaml`, `Caddyfile` | tag `18-3.6`; `/driver/*` giữ tiền tố | tag kèm mã băm; bỏ tiền tố, chuyển `/driver` |
| 8 | `compose.yaml`, volume db | `/var/lib/postgresql/data` | `/var/lib/postgresql` |
| 8 | `Caddyfile` | không có `/actuator` | `/actuator/health` đi tới app, còn lại 404 |

### Ảnh `tms-postgres` và `bootstrap.sh` (P03-T02b)

**Vênh 1:** ADR-11 và tab 8 ghi giữ WAL 14 ngày cùng 2 bản full, và để Data Lifecycle Manager chụp cả snapshot trước triển khai. pgBackRest hết hạn WAL theo số bản full; DLM không chụp theo yêu cầu.

**Chốt:** ADR-26.

**Vênh 2:** tab 8 § Dựng lại ghi `bootstrap.sh` "kéo ảnh từ ECR", nhưng ảnh `tms-app` gắn tag theo bản phát hành, máy mới chưa biết tag nào.

**Chốt:** `bootstrap.sh` kéo sẵn `caddy`, `redis` và, khi được cho biết tag (`DB_IMAGE_TAG`), `tms-postgres`. Ảnh `tms-app` do lần triển khai đầu kéo.

**Vênh 3:** tab 8 dựng ảnh cơ sở dữ liệu từ `postgis/postgis`, nhưng ảnh `postgis/postgis:18-3.6` chỉ có bản amd64, còn máy chủ là t4g (ARM64, ADR-10).

**Chốt (chủ dự án chọn 2026-12-02):** `tms-postgres` dựng từ ảnh `postgres:18` chính thức, cài PostGIS 3.6 và pgBackRest từ kho PGDG (kho lưu trữ `apt-archive.postgresql.org`, vì kho chính đã lên PostGIS 3.7). Máy lập trình và CI backend (amd64) vẫn dùng `postgis/postgis:18-3.6`, nên bản vá có thể lệch nhau; kiểm thử khói của ảnh ứng dụng (P03-T03a) chạy migration trên đúng ảnh `tms-postgres`.

**Docs im lặng:** Docker lấy ảnh ECR bằng `amazon-ecr-credential-helper` (không lưu mật khẩu trên máy). Docker Compose tải đúng một bản, kiểm sha256. CloudWatch agent gửi bộ nhớ, đĩa và swap mỗi phút.

| Tab | Chỗ | Cũ | Mới |
|---|---|---|---|
| 8 | Sao lưu, dòng WAL | giữ 14 ngày | theo 2 bản full, 7–14 ngày |
| 8 | Dựng lại, bước 2 | kéo ảnh từ ECR | kéo sẵn ảnh không đổi theo bản |
| 8 | `compose.yaml`, ảnh `db` | `postgis/postgis` + pgBackRest | `postgres:18` + PostGIS, pgBackRest |
| 11 | ADR-11 | – | thay một phần bởi ADR-26 |

### Ảnh ứng dụng và profile `aws` (P03-T03a)

**Docs im lặng:** ảnh `tms-app` chạy bằng người dùng không phải root (uid 10001), profile `aws` bật sẵn trong ảnh. Ứng dụng tin header chuyển tiếp để thấy đúng địa chỉ và giao thức của người gọi, nên Caddy bỏ `Forwarded`, `X-Forwarded-Prefix`, `X-Forwarded-Port`, `X-Forwarded-Ssl` do client gửi (còn `X-Forwarded-For`, `-Host`, `-Proto` Caddy tự ghi đè).

| Tab | Chỗ | Cũ | Mới |
|---|---|---|---|
| 8 | `Caddyfile` | không bỏ header chuyển tiếp | bỏ các header client gửi mà Caddy không ghi đè |

### Triển khai `staging` (P03-T03b)

**Vênh 1:** tab 8 ghi SSM Run Command "chép file tĩnh", nhưng Run Command không tải file lên máy được.

**Chốt:** workflow đẩy gói phát hành (`release.tgz`, `release.sha256`, `deploy.sh`) lên `s3://<bucket static>/releases/<mã commit>/`; lệnh SSM tải `deploy.sh` rồi chạy.

**Vênh 2:** tab 8 yêu cầu kiểm nhanh có đăng nhập, mở màn hình điều phối, gửi sự kiện tài xế và cảnh báo `sos.hotline`; những thứ đó chưa có trước P04.

**Chốt:** P03 chỉ kiểm `/actuator/health`; `smoke.sh` ghi rõ phần bỏ qua, các phase sau thêm vào.

**Docs im lặng:** merge ngoài giờ chạy `staging` thì workflow bật máy, triển khai rồi tắt lại. `deploy.sh` chạy `pgbackrest stanza-create` và `check` sau khi ứng dụng khoẻ, nên đường sao lưu hỏng làm lần triển khai đỏ. Ảnh Docker cũ hơn 7 ngày không còn dùng bị dọn trên máy. Giá trị trong `/opt/tms/.env` không được chứa dấu nháy đơn, xuống dòng hay kết thúc bằng `\`. `.previous_tag` ghi bản gần nhất đã qua kiểm tra nhanh. Kho GitHub công khai nên `deploy.sh` không in log ứng dụng ra đầu ra SSM: log lỗi nằm ở log group `/tms/{env}/app` và `/opt/tms/last-failed-deploy.log`; mã tài khoản AWS được che trong log workflow, và ARN vai trò triển khai đặt ở GitHub `secrets` (bước in đầu vào của action chạy trước khi việc che có hiệu lực). CI của PR quét Trivy hai ảnh chỉ để báo, bước chặn nằm ở `main.yml`.

| Tab | Chỗ | Cũ | Mới |
|---|---|---|---|
| 8 | Khi merge vào `master`, bước 2 và 3 | chép file tĩnh; kiểm nhanh đủ bốn việc | gói phát hành qua S3; trước P04 chỉ kiểm health |

### Triển khai `production` (P03-T04)

**Docs im lặng:**

- Trước khi chạy, workflow dừng nếu môi trường `production` chưa đặt người duyệt (GitHub tự tạo môi trường không có luật nào), hoặc commit của tag chưa có job `deploy-staging` xanh.
- Bật bằng biến riêng `AWS_PROD_DEPLOY_ENABLED`, vì `staging` được dựng trước.
- Khung 22:00–05:00 tính lúc job chạy, tức sau khi duyệt, và kiểm lại ngay trước khi khởi động lại ứng dụng; re-run không giữ lý do vượt khung. Vá lỗi nghiêm trọng ngoài khung: chạy tay (`workflow_dispatch`) kèm lý do, lý do ghi vào log của lần chạy.
- Gói phát hành tải từ bucket `staging`, kiểm `sha256` và hai ảnh trên ECR, rồi mới chụp snapshot và đưa sang bucket `prod`.
- ECR giữ 20 ảnh `tms-app` (tab 8) nên chỉ quay lại được bản còn trong số đó.

| Tab | Chỗ | Cũ | Mới |
|---|---|---|---|
| 8 | Triển khai chính thức, bước 2 | ngoại lệ không nói cách làm | chạy tay kèm lý do; runbook `deploy.md` |

### Sao lưu và khôi phục thử (P03-T05)

**Docs im lặng:**

- Hẹn giờ bằng systemd; unit đi trong gói phát hành và `deploy.sh` cài, nên đổi lịch chỉ cần triển khai. `Persistent=true`: máy tắt lúc 02:00 (`staging`) thì chạy bù khi bật. `deploy.sh` và `backup.sh` dùng chung một khoá, nên triển khai chờ sao lưu xong (tối đa 10 phút). Gói phát hành mang cả `bootstrap.sh` để dựng lại máy.
- Tuổi của bản WAL đẩy gần nhất được đo mỗi 5 phút (`TMS/Backup` `WalArchiveAgeSeconds`, chiều `Env`). Không đọc được thì không gửi gì, để cảnh báo coi thiếu dữ liệu là lỗi.
- Khôi phục thử chạy từ máy của chủ dự án, không phải workflow. Máy tạm không đọc SSM, tắt `archive_mode`, không mang tag `env`, và tự huỷ sau 4 giờ nếu mất kết nối. `bootstrap.sh` nhận `ECR_REGISTRY` và `SKIP_CLOUDWATCH_AGENT=1` cho trường hợp này.

| Tab | Chỗ | Cũ | Mới |
|---|---|---|---|
| 8 | Sao lưu, bản đầy đủ / chênh lệch | không nói cách hẹn giờ | hẹn giờ systemd, chạy bù |

### Số đo của ứng dụng (P03-T06)

**Docs im lặng:**

- Spring Boot 4.1 không tự cấu hình CloudWatch, nên ứng dụng tự khai báo registry; chỉ bật ở profile `aws` (`tms.metrics.cloudwatch.enabled`).
- Chỉ số đo `tms.*` được gửi (mỗi số đo tính tiền riêng), namespace `TMS/App`, chiều `env`, mỗi phút.
- Cảnh báo "mất Redis" dựa trên `tms.redis.unavailable` (PING), vì không ai đọc cache thì bộ đếm lỗi cache không tăng.

| Tab | Chỗ | Cũ | Mới |
|---|---|---|---|
| 8 | Giám sát, số đo nghiệp vụ | chỉ nói "qua Micrometer" | namespace, bộ lọc `tms.*`, chiều `env` |

### Cảnh báo (P03-T06)

**Docs im lặng:**

- `staging` tắt ban đêm: không có cảnh báo health check và đẩy WAL (sẽ báo giả).
- Số đo health check của Route 53 chỉ ở `us-east-1`, nên `prod` có thêm một kênh SNS ở đó (thêm một thư xác nhận).
- Tỷ lệ 5xx đếm bằng bộ lọc trên log truy cập của Caddy; `/actuator/health` không tính.
- Bộ nhớ và đĩa theo số đo của CloudWatch agent; số đo thiếu không báo (máy chết do health check lo).
- Cảnh báo WAL cần hai chu kỳ 5 phút vượt 30 phút (tránh báo giả khi một lần đo lỡ nhịp), nên thư tới khi WAL đã cũ khoảng 35–40 phút.
- Ba cảnh báo của tab 8 chưa có số đo (nguồn vị trí, tỷ lệ `REJECTED`, việc dọn dữ liệu) thêm ở P14, P07, P17.

| Tab | Chỗ | Cũ | Mới |
|---|---|---|---|
| 8 | Giám sát, đoạn sau bảng cảnh báo | chỉ nói "qua SNS" | kênh `us-east-1`, `staging` bỏ hai cảnh báo |

### Trivy với ảnh `tms-postgres` (P03-T03)

**Chủ dự án chốt (2026-12-02):** riêng ảnh `tms-postgres`, Trivy chỉ chặn lỗ hổng High/Critical **đã có bản vá**. Ảnh `tms-app` và bước quét phụ thuộc giữ nguyên: High trở lên là lỗi.

- Lý do: bản quét ngày 2026-12-02 thấy 95 lỗ hổng High/Critical ở gói Debian của ảnh gốc, phần lớn chưa có bản vá, nên chặn cả chúng thì không lần triển khai nào qua được.
- Phần đã có bản vá được vá, không thêm ngoại lệ: `libzstd1` và `zstd` nâng lên bản vá; `gosu` kèm ảnh gốc (1.20, cũng là bản phát hành mới nhất) dựng bằng Go 1.24.6, nên Dockerfile dựng lại đúng commit đó bằng Go mới hơn.
- Dự án `gosu` khuyên xét bằng `govulncheck` thay vì phiên bản Go; dựng lại được chọn vì không phải giữ danh sách ngoại lệ có hạn.
- Bước dựng này ghi đè `gosu` của ảnh gốc và Dependabot không nâng commit đã ghim: khi có bản `gosu` mới dựng bằng Go không còn lỗ hổng có bản vá thì bỏ bước dựng.
- Ảnh chỉ được build và quét khi thư mục `infra/postgres` đổi, nên bản vá Debian ra sau đó chỉ vào ảnh ở lần đổi kế tiếp (Dependabot nâng ảnh gốc hằng tuần).

| Tab | Chỗ | Cũ | Mới |
|---|---|---|---|
| 7 | Thư viện có lỗ hổng | High trở lên thì build lỗi | thêm: `tms-postgres` chỉ chặn lỗ hổng đã có bản vá |
| 9 | Definition of Done | không còn cảnh báo High từ Trivy | cùng ngoại lệ cho `tms-postgres` |

### Việc còn treo của P03 (P03-T06, 2026-12-03)

Chủ dự án giao làm nốt các việc còn treo. Hai lựa chọn dưới đây theo **đề xuất của phiên điều phối**, chủ dự án chưa xác nhận từng điểm và đổi được:

- **Sao lưu thất bại có cảnh báo** (mức Cao, cả `staging` và `prod`): `tms-backup-full.service` và `tms-backup-diff.service` có `OnFailure=` chạy `backup-failed.sh`, đẩy `TMS/Backup` `BackupFailed=1`. Hai đơn vị sao lưu dùng `Wants=docker.service` (không `Requires=`) để Docker hỏng vẫn thành lần chạy lỗi; gửi số đo hỏng thì thử lại mỗi 5 phút. Không có thư "hết báo". Không phủ trường hợp hẹn giờ không chạy.
- **`/actuator/health` vẫn công khai** cho Route 53, không thêm plugin giới hạn tần suất cho Caddy (là thành phần mới). Kết quả đệm 10 giây (`management.endpoint.health.cache.time-to-live`); health check thấy lỗi chậm hơn tối đa 10 giây. Actuator bỏ qua đệm khi có tham số, nên Caddy xoá chuỗi truy vấn của đường này. Đệm không khoá khi làm mới: các lượt gọi đến cùng lúc đệm hết hạn vẫn xuống cơ sở dữ liệu. Rủi ro gọi dồn dập được chấp nhận. Cảnh báo mất Redis không đổi vì đo bằng PING riêng.

| Tab | Chỗ | Cũ | Mới |
|---|---|---|---|
| 7 | Endpoint công khai | health chưa giới hạn số lần gọi | thêm đệm 10 giây, rủi ro được chấp nhận |
| 8 | Bảng cảnh báo | không có sao lưu thất bại | thêm một dòng |
| 8 | Caddyfile | chuyển nguyên yêu cầu health | bỏ chuỗi truy vấn |

---

## Đ-34. P04 · Đăng nhập, tài khoản, vai trò, cài đặt, đồng ý (2026-12-03)

**Chủ dự án chốt (2026-12-03):**

1. **Quyền `DELETE` cho `tms_app` trên `identity.user_branches`:** khi quản trị cập nhật danh sách chi nhánh gán cho người dùng (`PUT /api/v1/users/{id}`), bảng nối `identity.user_branches` không có `archived_at` nên cần xoá dòng cũ rồi chèn tập mới. Migration `V202612041000__identity_grant_delete_user_branches.sql` cấp `grant delete on identity.user_branches to tms_app`, bổ sung vào danh sách bảng `tms_app` được `DELETE` tại tab 3 § Quyền cơ sở dữ liệu.
2. **Chặn mất quyền `user.manage` cuối cùng (`422 LAST_USER_MANAGER`):** dưới khoá `authz_policy_version`, mọi thao tác khoá tài khoản (`DISABLED`), gỡ vai trò khỏi người dùng, bỏ `user.manage` khỏi vai trò, hoặc lưu trữ vai trò tuỳ chỉnh đều kiểm tra còn ít nhất 1 tài khoản `ACTIVE` giữ quyền `user.manage` trong công ty hay không; nếu không thì từ chối với `422 LAST_USER_MANAGER`.
3. **Thư viện BouncyCastle (`org.bouncycastle:bcprov-jdk18on:1.85`):** thêm vào `backend/pom.xml` vì `Argon2PasswordEncoder` của Spring Security yêu cầu BouncyCastle lúc chạy (PLT-01, tab 7).
4. **Endpoint bổ sung cho PLT-01 / PLT-02 / PLT-06:** `GET /users/{id}/sessions`, `POST /users/{id}/sessions/{sessionId}/revoke`, `POST /roles/{id}/archive`, `GET /driver/consents`.

| Tab | Chỗ | Cũ | Mới |
|---|---|---|---|
| 3 | Quyền cơ sở dữ liệu (`tms_app`) | chưa có `identity.user_branches` trong danh sách `DELETE` | thêm `identity.user_branches` |
| 4 | Mã lỗi 422, Danh mục endpoint Nền tảng & Tài xế | chưa có `LAST_USER_MANAGER` và các endpoint chi tiết phiên / lưu trữ vai trò | bổ sung `LAST_USER_MANAGER` và các endpoint tương ứng |
| 7 | Quyền (`casbin_rule`) | chưa quy định chặn gỡ `user.manage` cuối cùng | thêm quy tắc `422 LAST_USER_MANAGER` |

---

## Đ-35. P08 · Đơn hàng (2026-12-07)

**Chủ dự án chốt (2026-12-07):**

1. **Sửa đơn không xoá dòng.** `tms_app` không có quyền `DELETE` trên `ordering.order_points` và `ordering.order_items` (tab 3 § Quyền cơ sở dữ liệu), và dữ liệu nghiệp vụ không bị xoá. Điểm được ghi đè theo `seq`; điểm bị gỡ chuyển `CANCELLED` và được dùng lại nếu `seq` đó xuất hiện lại; dòng hàng bị gỡ ghi vào cột mới `order_items.archived_at`. Hệ quả: `seq` không được trùng trong một đơn (`VALIDATION_FAILED`, `DUPLICATE_SEQ`).
2. **Đơn đã vào chuyến.** Khi đơn không ở `UNASSIGNED`, `PUT /orders/{id}` chỉ đổi thông tin chung; điểm hoặc dòng hàng khác bản hiện tại thì trả `409 INVALID_STATE_TRANSITION`, không lặng lẽ bỏ qua.
3. **File xuất** dùng bucket `…-proofs`, tiền tố `exports/`, có vòng đời xoá sau 7 ngày. Không tạo bucket thứ tư (ADR-10, Đ-30).

4. **Đơn cha khi chưa đơn con nào chạy** giữ nguyên trạng thái (thường là `UNASSIGNED`), không chuyển `PARTIALLY_DONE`.
5. **`OrderCompleted` chỉ phát cho đơn con**, kèm `parentOrderId`; đơn cha không phát để `settlement` không tính hai lần. Sự kiện thêm `returnOfOrderId` và `addressText` của điểm.

**Quyết định khi làm (chủ dự án đổi được):** xuất danh sách đơn (ORD-05) chạy ngay trong yêu cầu vì khối lượng nhỏ, vẫn ghi `shared.export_jobs` và trả URL qua `GET /exports/{id}`; bảng kê tháng (RPT-01) vẫn tạo bất đồng bộ như tab 6.

| Tab | Chỗ | Cũ | Mới |
|---|---|---|---|
| 2 | § Đơn | không nói về sửa điểm và dòng hàng | thêm đoạn "Sửa đơn"; thêm câu về đơn cha chưa chạy |
| 4 | `OrderCompleted` | không nói đơn cha | chỉ đơn con, thêm `parentOrderId`, `returnOfOrderId`, `addressText` |
| 3 | DDL `order_items` | không có `archived_at` | thêm cột |
| 6 | § Xuất file | không nêu bucket | `…-proofs`, `exports/` |
| 8 | S3 `…-proofs` | chưa có vòng đời cho `exports/` | xoá sau 7 ngày |

## Đ-36. P08 · Văn phòng tải ảnh cho đơn trả hàng (2026-12-07)

- **Vấn đề:** BR-06 bắt buộc đơn trả hàng có ảnh, nhưng tab 4 chỉ có `POST /driver/uploads` cho tài xế; điều phối trên web quản trị không có cách đưa ảnh lên.
- **Chốt (chủ dự án):** thêm `POST /api/v1/orders/{id}/uploads` (`order.write`), nhận `contentType` (`image/jpeg`, `image/png`) và `contentLength` (tối đa 10 MB), trả `key`, `url`, `headers`, `expiresAt` (15 phút). Ảnh lưu ở bucket `proofs`, khoá `orders/{companyId}/{orderId}/{uuid}`.
- `POST /orders/{id}/return` chỉ nhận khoá ảnh thuộc thư mục của chính đơn đó và đã có trong kho (422 `VALIDATION_FAILED`). Luồng `OrderApi.createReturnOrder` (P13) dùng ảnh của tài xế nên không áp ràng buộc này.
- Đã gộp vào tab 4.

## Đ-37. P09 · Chuyến, chuyến của tài xế, thông báo (2026-12-07)

**Chủ dự án chốt (2026-12-07).** Mỗi mục được gộp vào tab trong PR của task dùng tới nó.

1. **Hẹn lại điểm đang nằm trong chuyến thì chặn:** điểm `PLANNED` hoặc `IN_PROGRESS` trả `409 INVALID_STATE_TRANSITION`.
2. **Chưa lọc theo chi nhánh:** `trips.branch_id` được lưu nhưng chưa dùng để lọc.
3. **`GET /api/v1/driver/trips/{id}`** (`driver.self`): chuyến không phải của mình hoặc không còn được xem trả 404 (BR-19).
4. **Sự kiện tài xế đến muộn:** người đang hoặc từng được giao chuyến mà tiền điều kiện không còn đúng thì `CONFLICT`, ghi `driver_events`, phát `SyncConflictDetected` (BR-16). `REJECTED` chỉ khi chuyến không tồn tại, người gửi chưa từng được giao, hoặc thiếu trường.
5. **`tripVersion` của `CHANGE_ACKNOWLEDGED` là `waybill_version`.**
6. **Sự kiện `Trip*` mang `tripCode`** vì `notification` không được gọi `dispatch`.
7. **`dispatch.trips.waybill_version int not null default 1`:** tăng khi xe, tài xế hoặc điểm của chuyến đổi; không dùng `version`.
8. **`ordering.order_points.stop_task_changed_at timestamptz`:** `order` bỏ qua `StopTaskChanged` có `occurredAt` cũ hơn giá trị này.
9. **`GET /driver/trips` trả thêm `visibleTripIds`:** mọi chuyến tài xế còn được xem, để máy xoá chuyến đã thu hồi.
10. **`dispatch` nghe thêm `OrderUpdated`:** đơn đã vào chuyến thì cập nhật `trips.updated_at`, tăng `waybill_version`, phát `TripChanged`.
11. **Gộp và sắp điểm khi tạo chuyến:** mọi điểm lấy theo thứ tự `orderIds`, rồi mọi điểm giao; các điểm cùng loại có cùng `location_id` gộp thành một điểm dừng. Địa chỉ nhập tay không gộp.
12. **`TRIP_SEEN` đến muộn** (chuyến đã `ACCEPTED` trở đi, vẫn của người đó): `APPLIED`, không đổi gì.

**Quyết định khi làm (chủ dự án đổi được):** `POST /trips` nhận `orderIds`, `plannedStartAt`, `plannedEndAt`, chỉ tạo chuyến `OWN` (thuê ngoài ở P14) và chỉ lấy điểm `UNPLANNED` chưa có việc hiệu lực; đơn không còn điểm nào gán được (kể cả đơn cha đã tách) trả `422 VALIDATION_FAILED` với `errors[].code = ORDER_NOT_ASSIGNABLE`. `assign` chỉ nhận chuyến `DRAFT`; xe hoặc tài xế không tồn tại trả `VEHICLE_NOT_FOUND`, `DRIVER_NOT_FOUND`; rơ-moóc gán vào ô xe (hoặc ngược lại) trả `VEHICLE_KIND_INVALID`.
- `dispatch` nghe thêm `OrderSplit`: đơn cha đã tách còn việc chờ trên chuyến (khe hở khi sự kiện chưa tới `order`) thì huỷ việc đó (BR-03).

- `dispatch` cần chuyến đã gán đủ xe, tài xế (`TRIP_NOT_ASSIGNED`) và còn việc chờ (`TRIP_HAS_NO_TASK`). `recall` giữ xe và tài xế, bỏ mốc gửi và mốc đã xem.
- Yêu cầu bằng chứng: việc lấy chỉ chép số ảnh lấy hàng; chữ ký, ảnh biên bản, tên người nhận, thu chứng từ gốc chỉ áp cho việc giao.
- `TripChanged` chỉ phát khi chuyến đang ở chỗ tài xế (`DISPATCHED`, `ACCEPTED`, `IN_PROGRESS`, `TRANSFERRED`); chuyến nháp đổi thì không báo ai.

- Con trỏ của `/driver/trips?since=` là mốc giờ máy chủ được hỏi; lần sau trả cả thay đổi trong 2 phút trước mốc đó. Con trỏ không đọc được trả `422` (`CURSOR_INVALID`). Chuyến trả không phân trang vì một tài xế chỉ có ít chuyến.

- Việc đã `CANCELLED` hoặc `TRANSFERRED` vẫn hiện trên chuyến của tài xế nhưng không kèm tên và số điện thoại người liên hệ.

- App tài xế: xoá chuyến và người liên hệ trên máy khi đăng xuất, khi gặp `401` và khi đổi người đăng nhập; mở lại lúc mất sóng thì dùng phiên lưu lần gần nhất. Sự kiện bị `CONFLICT` hoặc `REJECTED` thì lần kéo kế tiếp lấy lại toàn bộ chuyến. `TRIP_SEEN` được ghi mỗi lần mở một chuyến `DISPATCHED` mà hàng chờ chưa có (máy chủ chỉ giữ mốc đầu), để chuyến thu hồi rồi gửi lại vẫn được báo đã xem. Phiên bản giấy vận tải đã xem được giữ qua đăng xuất, chỉ xoá khi người khác đăng nhập.

**Còn mở:** số giấy phép kinh doanh vận tải, địa chỉ, điện thoại công ty (`shared.companies`) chưa có chỗ nhập; cần chốt trước khi phát hành giấy vận tải.

## Đ-38. P10 · Điều phối, gán xe, nhắc hạn, việc cần xử lý (2026-12-08)

**Chủ dự án chốt (2026-12-08).**

1. **Tải cộng dồn tính dư:** cả đơn lên xe tại điểm lấy đầu tiên, xuống sau điểm giao cuối cùng; chuyến không có điểm lấy của đơn thì coi như hàng đã ở trên xe từ đầu; đơn thiếu số liệu tính 0; đơn có điểm giao thất bại thì coi như hàng còn trên xe (BR-06). Số liệu lấy từ tổng của đơn (`total_weight_kg`, `total_volume_m3`, `total_pallets`), không cộng từ dòng hàng.
2. **Thiếu hồ sơ giấy tờ bắt buộc của xe cũng chặn** (`DOCUMENT_EXPIRED`), không chỉ giấy đã hết hạn.
3. **Gán xe cần đủ giờ dự kiến:** thiếu `plannedStartAt` hoặc `plannedEndAt` thì `assign` và `eligible-*` trả `422 VALIDATION_FAILED` với `errors[].code = TRIP_TIME_REQUIRED`.
4. **Sửa chuyến và gửi chuyến kiểm lại BR-07, BR-08.** `PUT` làm phát sinh cảnh báo BR-09 mới chưa xác nhận thì `409 WARNINGS_NOT_ACKNOWLEDGED`.

**Đề xuất khi lập kế hoạch, chủ dự án duyệt cùng kế hoạch.**

5. Xe không rõ tải trọng mà chuyến có hàng thì `OVER_CAPACITY`; không rõ thể tích thì không xét thể tích; `required_vehicle_type_id` chỉ để hiển thị.
6. `PUT /trips/{id}` nhận chuyến `DRAFT`, `DISPATCHED`, `ACCEPTED`, `IN_PROGRESS`. Không bớt được đơn còn việc đã khác `PENDING`; điểm đã khác `PENDING`, `CANCELLED` (đang tới, đã đến, đã xong) không đổi chỗ. Thân: `{version, orderIds (đủ mọi đơn), stopSequence?, plannedStartAt, plannedEndAt, acknowledgedWarnings?}`; `stopSequence` sai tập điểm trả `STOP_SEQUENCE_INVALID`.
7. `POST /trips/{id}/cancel` bắt buộc `reasonCode` nhóm `CANCEL` (`REASON_REQUIRED`); lý do lưu ở `audit_log` vì `trips` không có cột lý do. Chuyến đang chạy bị huỷ thì `late_cancel = true`.
8. Nhắc hạn giấy tờ gửi người có `trip.dispatch`; GPLX gửi thêm chính tài xế. Tiêu đề không có họ tên. Bản đã có bản cùng loại hạn xa hơn thì không nhắc; đổi ngày hết hạn thì nhắc lại từ đầu.
9. `TRIP_UNSEEN` mức `HIGH`, một việc cho mỗi lần gửi, không tự đóng. Việc cần xử lý đóng được cả khi chưa ai nhận.
10. `GET /trips/{id}/eligible-drivers?vehicleId=&trailerId=` mặc định theo xe, rơ-moóc đã gán; chưa có xe thì không xét hạng GPLX. `eligible-vehicles?trailerId=` để xét đầu kéo với rơ-moóc.
11. Xe và tài xế cùng không đủ điều kiện thì báo lỗi xe trước.

**Chi tiết khi làm.**

- `GET /trips?date=&status=&page=&size=`: `date` là ngày Việt Nam giao với giờ dự kiến.
- `GET /dispatch-board?date=` (bỏ `date` thì là hôm nay theo giờ Việt Nam) trả `trips` (chưa huỷ, giao với ngày chọn, kèm chuyến nháp chưa có giờ; hôm nay thì kèm mọi chuyến đang chạy, Đ-77), `waitingOrders` (tối đa 200 đơn `UNASSIGNED`, `RESCHEDULED`, cũ trước) và `vehicles`. Vì không JOIN xuyên schema nên chuyến đọc bằng một truy vấn trong `dispatch`, đơn chờ qua `OrderApi`, xe và tên qua `FleetApi`, `MasterdataApi`.
- `GET /work-items?status=` mặc định chỉ việc chưa đóng; `assign {version}` chỉ để tự nhận việc, không giao cho người khác (chủ dự án chốt 2026-12-09, vì `dispatch` không được gọi `identity` để kiểm người nhận); `close {version, resolutionNote}`.
- `GET /fleet/expiring-documents`: đã hết hạn và hết hạn trong mốc nhắc xa nhất.
- Sự kiện `DocumentExpiring`, `DocumentExpired` mang `documentId, ownerType, ownerId, ownerLabel` (biển số), `docTypeName, expiresOn, daysLeft, driverUserId`.

## Đ-39. P11 · Mốc giờ tại điểm, bằng chứng, dẫn đường (2026-12-09)

**Đề xuất khi lập kế hoạch, chủ dự án duyệt cùng kế hoạch (2026-12-09).**

1. **Thứ tự thực tế của điểm dừng (`STOPS_REORDERED`, BR-11):** `dispatch.stops` thêm cột `actual_seq smallint` (`null` khi chưa đổi; tài xế đổi thứ tự thì gán `1..n` theo `stopIds[]`, giữ nguyên `seq` kế hoạch cho đối soát và tải cộng dồn). `GET /driver/trips` sắp điểm theo `coalesce(actual_seq, seq), seq` và trả thêm `actualSeq`. Payload `STOPS_REORDERED` bắt buộc `stopIds[]` (đủ tập điểm còn hiệu lực của chuyến, các điểm đã bắt đầu làm hoặc kết thúc giữ nguyên vị trí đầu) và `reasonCode` nhóm `SKIP` (`note` tuỳ chọn nếu mã lý do không bắt buộc ghi chú).
2. **Sự kiện mốc giờ sai thứ tự tại máy chủ (BR-11):** khi chuyến đang ở tài xế (`ACCEPTED`, `IN_PROGRESS`) và điểm chưa bị `CANCELLED` hay `TRANSFERRED`, nếu sự kiện nhảy cóc hoặc đảo thứ tự (vd. `STOP_WORK_STARTED` hoặc `TASK_COMPLETED` đến trước `STOP_ARRIVED`, `STOP_DEPARTED` đến trước khi các việc xong, hoặc mốc trước đến muộn sau khi điểm đã qua bước sau), máy chủ vẫn ghi mốc giờ tương ứng (không ghi đè mốc đã có), chỉ tiến trạng thái điểm về phía trước (không lùi trạng thái đã qua) và gắn cờ `out_of_order` (`APPLIED_WITH_FLAGS`). Riêng điểm `SKIPPED` nhận `STOP_ARRIVED` là quay lại hợp lệ theo Đ-29, chuyển `ARRIVED` không gắn cờ `out_of_order`. Chuyến không còn ở tài xế hoặc điểm đã `CANCELLED`/`TRANSFERRED` thì trả `CONFLICT` (BR-16, Đ-37).
3. **Hợp đồng `POST /api/v1/driver/uploads` (`driver.self`):** nhận `{key, contentType, contentLength, sha256}` với `key` do máy tài xế định sẵn theo mẫu `proofs/{companyId}/{yyyy}/{mm}/{proofId}.{jpg|png}` (`image/jpeg` ↔ `.jpg` cho ảnh chụp, `image/png` ↔ `.png` cho chữ ký), `1 <= contentLength <= 2097152` (2 MB), `sha256` (64 ký tự hex chữ thường); trả `{key, url, headers, expiresAt}` có hạn 15 phút. Khi xử lý sự kiện có ảnh/chữ ký, máy chủ kiểm khoá thuộc công ty của người gửi, `HeadObject` tồn tại và ≤ 2 MB, đọc tệp kiểm magic bytes khớp định dạng và lưu `sha256`, `bytes`, `content_type` vào `execution.proofs`; tệp chưa tải lên hoặc không hợp lệ thì sự kiện nhận `REJECTED` (không lưu `driver_events`, gửi lại được, Đ-02).
4. **Cờ `captureFallback` cho từng ảnh và mã lý do `REJECTED` trong `events:batch`:** payload sự kiện có ảnh giữ nguyên `photoKeys: string[]`, `documentPhotoKeys: string[]`, `odometerPhotoKey: string` và thêm trường tuỳ chọn `captureFallbackKeys?: string[]` liệt kê các khoá chụp qua `<input capture>` (Đ-03). Phần tử `results[]` của `POST /driver/events:batch` có thêm trường tuỳ chọn `reasonCode` khi `result = REJECTED` (vd. `PROOF_REQUIRED` cho BR-12, `ODOMETER_REQUIRED` cho BR-14).
5. **Tự chuyển điểm kế tiếp sang `EN_ROUTE`:** khi `TRIP_STARTED`, `STOP_DEPARTED` hoặc `STOP_SKIPPED` (và khi `STOPS_REORDERED` đổi điểm chờ đầu tiên), nếu chuyến chưa có điểm nào đang `EN_ROUTE`, `ARRIVED` hoặc `IN_SERVICE` thì điểm `PENDING` đầu tiên theo `coalesce(actual_seq, seq), seq` chuyển sang `EN_ROUTE`.

## Đ-40. P12 · Luồng SSE, bản đồ đội xe, đổi xe, xung đột đồng bộ (2026-12-09)

**Đề xuất khi làm phase, chủ dự án duyệt cùng PR.**

1. **Nội dung tin SSE chỉ mang mã (P12-T01):** `trip` mang `tripId` và `status`; điểm hiện tại không đi theo tin vì giao diện đã ghép từ `/dispatch-board` khi tải lại (Đ-24). `work-item` mang `workItemId`. Tin phát sau commit từ `TripStore`/`WorkItemStore` của `dispatch` qua `SsePublisher` (`shared`); người có `map.view` nhận `position`, người có `trip.read` nhận `trip` và `work-item`, mọi kết nối nhận `heartbeat`. Redis hỏng thì máy phát vẫn gửi cho các kết nối của chính nó, máy khác mất tin.
2. **Vị trí điện thoại lên bản đồ đội xe (P12-T02, chủ dự án chọn 2026-12-09):** `PhoneLocationsRecorded` thêm `vehicleId` và `tripId` (nullable): `execution` hỏi `DispatchApi.activeVehicleOf` xe và chuyến `ACCEPTED`/`IN_PROGRESS` của tài xế lúc nhận. `tracking` ghi `location_points` nguồn `PHONE` kèm `vehicle_id`, `trip_id`; cột `driver_id` của điểm `PHONE` giữ **user id** của tài xế (sự kiện không mang mã hồ sơ tài xế). Điểm mới nhất (theo `recorded_at`) cập nhật `vehicle_last_positions`; không có chuyến thì chỉ lưu điểm, không lên bản đồ. Tin SSE `position` mang `vehicleId`, `source`, `recordedAt` (không mang toạ độ; giao diện lấy toạ độ qua `GET /fleet-map`).
3. **`tracking.drop_location_partition(month date)` (Đ-09):** từ chối (`raise exception`) khi `tracking.trip_tracks` chưa tồn tại; bảng này thuộc P13/P14, tới lúc đó chưa xoá phân vùng nào.
4. **`POST /trips/{id}/transfer` (P12-T04, BR-26):** thân `{version, reasonCode, reasonNote?}`; `reasonCode` bắt buộc thuộc nhóm `INCIDENT` (mặc định `BREAKDOWN`), nhóm này đã có `requiresNote`. Chỉ chuyến `IN_PROGRESS` chuyển được (`INVALID_STATE_TRANSITION` ở trạng thái khác); không còn việc `PENDING` thì `422 VALIDATION_FAILED` mã `NOTHING_TO_TRANSFER`. Trả `{oldTrip, newTrip}`. Chuyến mới `DRAFT`, `OWN`, cùng giờ kế hoạch và chi nhánh, **chưa có xe và tài xế**; điểm mới giữ thứ tự thực tế (`coalesce(actual_seq, seq)`) của chuyến cũ. Việc cũ sang `TRANSFERRED` (trước khi tạo việc mới, vì chỉ mục `uq_stop_tasks_active`); `StopTaskChanged` cho việc mới mang thời điểm sau việc cũ 1 mili giây để `order` không bỏ qua. `TripTransferred` mang `tripId`, `tripCode`, `newTripId`, `newTripCode`, `driverUserId`; chưa có phân hệ nào nghe (tài xế nhận `TripChanged` như mọi đổi nội dung).
5. **`POST /trips/{id}/assign` trên chuyến đã gửi, đã nhận, đang chạy (P12-T04):** đổi xe và rơ-moóc được ở `DISPATCHED`, `ACCEPTED`, `IN_PROGRESS`, vẫn qua `EligibilityPolicy`, tăng `waybill_version`, phát `TripChanged`. Đổi **người lái** chỉ được khi `DISPATCHED` (chuyến về lại chờ người lái mới xem và nhận; người lái cũ nhận `TripRecalled`, người mới `TripDispatched`); `ACCEPTED` và `IN_PROGRESS` đổi người lái thì `409 INVALID_STATE_TRANSITION`, dùng chuyển chuyến.
6. **Việc cần xử lý `SYNC_CONFLICT` (P12-T05, BR-16):** `dispatch` nghe `SyncConflictDetected` (idempotent theo `eventId`), tạo `work_items` loại `SYNC_CONFLICT`, mức `NORMAL`, `trip_id` của sự kiện, `source_ref_type = 'DriverEvent'`, `source_ref_id` = mã sự kiện tài xế gây xung đột; tiêu đề nêu loại thao tác. `execution` vốn đã ghi sự kiện và giữ kết quả của tài xế (`driver_events` bất biến bằng trigger); ứng dụng tài xế đã hiện "Điều phối sẽ kiểm tra" khi nhận `CONFLICT` từ P09.
7. **Bảng của `tracking` (P12-T02):** `tracking.consent_lookup` là bản sao nguồn đồng ý (từ `ConsentGranted`/`ConsentWithdrawn`, Đ-24) để `tracking` quyết định có ghi vị trí PHONE hay không (BR-28); `vehicle_last_positions.source` có thêm CHECK `('DEVICE','PHONE')` theo quy ước text + CHECK.

## Đ-41. P13 · Ngoại lệ, hàng còn trên xe, km, sự cố/SOS (2026-12-09)

Chủ dự án chốt bốn chỗ tài liệu im lặng khi chuẩn bị P13 (plan chi tiết `docs/plan/chi-tiet/P13-ngoai-le-km-sos-mat-song.md`):

1. **Cờ `odometer_anomaly` (BR-14)** lưu trong `billable_facts.flags` của dòng `TOTAL_KM`; chỉ số "Km hợp lệ" đọc từ đó. Không thêm cột hay bảng.
2. **Hàng còn trên xe (Đ-17)** dùng WorkItem loại `STOP_ISSUE`, không thêm loại `RETURN_CARGO`. `TASK_FAILED` và huỷ muộn sau khi đã lấy hàng cũng tạo `STOP_ISSUE`.
3. **WorkItem mới:** `STOP_ISSUE` mức `NORMAL`, `INCIDENT` mức `HIGH`, `SOS` mức `CRITICAL`; chưa gán người phụ trách, điều phối tự nhận qua `assign` (Đ-38).
4. **Loại điểm cho Đ-12:** `execution` hỏi `DispatchApi` loại việc (lấy/giao) của `stop_task`, không đọc `ordering.order_points` và không bắt app gửi kèm.

Chốt thêm ngày 2026-12-10, trước khi viết mã:

5. **Dữ kiện `REDELIVERY_COUNT`** ghi một dòng cho mỗi điểm giao lại, `value_text` = bên gây ra; **`LATE_CANCEL`** ghi `value_numeric` = km đã chạy.
6. **Số lượng "đã lấy"** khi giao thất bại hoặc huỷ muộn (Đ-17) = số lượng kế hoạch của việc lấy đã xong, trừ phần thiếu (cộng phần thừa) đã ghi ở ngoại lệ lúc lấy hàng.
7. **Khối lượng thực giao** trong `OrderCompleted` (Đ-07, để lại từ P08) làm ở P13-T03.
8. **Bằng chứng khi có ngoại lệ (BR-12):** `TASK_ISSUE_REPORTED` đóng việc thành `DONE_WITH_ISSUES` vẫn phải đủ bằng chứng đã chép vào việc (ảnh, chữ ký, ảnh biên bản, tên người nhận). `TASK_FAILED` chỉ cần lý do và ảnh (BR-06).
9. **Nhiều ngoại lệ trên một việc:** việc đã `DONE_WITH_ISSUES` mà xe chưa rời điểm vẫn nhận thêm `TASK_ISSUE_REPORTED`; mỗi lần một `stop_issues` và một việc cần xử lý, trạng thái việc không đổi.

Chốt khi làm P13-T02 (cách hiện thực, trong phạm vi Đ-17):

10. **Còn hàng trên xe** khi: ngoại lệ ở điểm giao loại từ chối một phần hoặc giao thiếu (số lượng = phần thiếu đã ghi); giao thất bại toàn bộ; hoặc huỷ muộn sau khi việc lấy đã xong. Hàng hỏng và ngoại lệ lúc lấy không sinh đơn trả.
11. **Gắn vào chuyến** chỉ khi chuyến `ACCEPTED` hoặc `IN_PROGRESS`. Việc lấy của đơn trả được ghi sẵn `DONE` tại điểm đang đứng, điểm giao trả thêm vào cuối chuyến.
12. `work_items` thêm `stop_task_id`, `issue_type`, `issue_items`, `return_order_id` (tab 3). `DriverTripItem` thêm `id` để app ghi số lượng ngoại lệ theo dòng hàng.
13. **Không đoán được số lượng** (ngoại lệ không ghi dòng hàng; giao thất bại hoặc huỷ muộn trên đơn nhiều điểm giao) thì không tạo đơn trả tự động và không gắn được; điều phối chọn giao lại hoặc tạo đơn trả thủ công.
14. Đơn trả đã giao thì không đổi cách xử lý; giao lại chỉ cho điểm `FAILED` hoặc `DONE_WITH_ISSUES` (BR-05).

Chốt khi làm P13-T03 (2026-12-10):

15. **Có hàng hay rỗng** xét theo việc lấy và giao đã xong, không theo số kg: còn đơn đã lấy mà chưa giao hết thì chặng sau là có hàng, kể cả đơn không ghi khối lượng. `TripCompleted.stops[]` mang `loadedAfter` cạnh `loadAfterKg` (trống khi không đủ số liệu).
16. **Giao thất bại hoặc huỷ muộn trên đơn nhiều điểm giao:** chủ dự án chốt không tự tạo đơn trả; điều phối giao lại hoặc tạo đơn trả thủ công.
17. **Quãng đường** chỉ đo từ điểm của thiết bị GSHT (`source = DEVICE`); chưa có thiết bị thì `distance_unavailable`, điểm điện thoại không dùng để đo (tab 6 § Không có API).
18. Việc `DATA_ANOMALY` từ `DataAnomalyDetected` mức `NORMAL`.
19. Dữ kiện `WEIGHT_KG`, `VOLUME_M3`, `PACKAGES`, `PALLETS` tạm lấy theo đơn. Khối lượng thực giao (mục 7) còn nợ: dòng hàng không gắn theo điểm giao và `order` không nhận số lượng ngoại lệ.

Chốt khi làm P13-T04 (cần chủ dự án xác nhận):

20. **`incidents.trip_id` để trống được** (DDL Đ-05 ghi `not null`): tab 5 chỉ đòi "đang trong ca", SOS không được từ chối vì tài xế chưa có chuyến chạy. Chuyến lấy từ chuyến đang chạy của tài xế, không tin mã chuyến trên máy; `driver_id` để trống, người gửi đã có ở `driver_events`.
21. `work_items` thêm `escalated_at` để leo thang SOS đúng một lần.
22. **Hàng chờ dừng ở sự kiện còn chờ ảnh** (chủ dự án, 2026-12-10): gửi vượt sẽ làm sai thứ tự, ví dụ kết thúc chuyến tới trước ngoại lệ còn kẹt ảnh khiến ngoại lệ thành xung đột. Đổi lại, một ảnh chưa tải được sẽ giữ mọi thao tác phía sau cho tới khi tải xong. Ngoại lệ là `SOS_RAISED` và `LOCATION_SAMPLES` (không đổi trạng thái chuyến).

## Đ-42. P14 · Thiết bị GSHT, xe thuê ngoài, nhập bù, chứng từ gốc (2026-12-10)

Chủ dự án chốt bốn chỗ (plan chi tiết `docs/plan/chi-tiet/P14-gsht-thue-ngoai-nhap-bu-chung-tu.md`):

1. **Chuyến thuê ngoài xuất phát bằng "Gửi":** `POST /trips/{id}/dispatch` đưa `DRAFT → IN_PROGRESS`, phát `TripStarted`, không có nhận chuyến.
2. **Xe thuê ngoài không bắt buộc km và ảnh đồng hồ** (BR-14 chỉ cho xe công ty); thiếu thì `distance_unavailable`.
3. **Nhập bù:** lý do nhóm `BACKFILL` và ít nhất một ảnh chứng từ thay bằng chứng của BR-12; tên người nhận vẫn bắt buộc khi khách yêu cầu.
4. **Văn phòng bấm "Đã nhận" khi chưa thu:** ghi `COLLECTED_BY_DRIVER` rồi `RECEIVED_BY_OFFICE`, hai dòng nhật ký.

Chốt khi hiện thực (trong phạm vi tài liệu, chủ dự án xem lại):

5. Biển số nhà xe tối đa 20 ký tự, tên tài xế 200, điện thoại 20. Thông tin thuê ngoài chỉ sửa khi chuyến `DRAFT`.
6. **Nhập bù** có `POST /trips/{id}/backfill-uploads` riêng. Sự kiện mang `source = BACKFILL`, cờ `backfilled`, không xét lệch đồng hồ và vùng địa lý, không mở ca, không ghi vị trí; giờ ở tương lai bị từ chối; xung đột không tạo việc `SYNC_CONFLICT` vì người nhập thấy kết quả ngay. Ảnh chứng từ lưu thành dòng `proofs` loại `DOCUMENT_PHOTO` cho từng sự kiện được ghi. Lý do và ghi chú nằm trong `payload`. `STOPS_REORDERED` không nhập bù được.
7. `tracking.active_trips` dựng từ `TripStarted`, `TripTransferred`, `TripCompleted`, `TripCancelled`; `VehiclePositionStale` phát **một lần cho mỗi đợt mất tín hiệu** và **chỉ cho xe đã gắn thiết bị**, tránh báo hàng loạt khi chưa lắp GSHT.
8. **Chứng từ gốc:** đơn con khi tách chép bản ghi của đơn cha; đơn cha đã tách và đơn đã huỷ mà chưa thu chuyển `NOT_REQUIRED`. Đơn tạo trước P14 chỉ có bản ghi khi tài xế báo đã thu; không chạy bù. `GET /paperwork` không lọc trạng thái trả đơn còn nợ: chưa về văn phòng, hoặc đã về mà còn phải trả khách.
9. `drop_location_partition` từ chối khi còn điểm thuộc chuyến chưa có `trip_tracks` (trước đó chỉ kiểm bảng có tồn tại).
10. Nguồn thiết bị chọn bằng biến môi trường `TMS_TRACKING_PROVIDER` (`none` mặc định, `simulated`). Adapter thật, retry và circuit breaker làm khi chốt ADR-08.
11. Màn hình nhập bù chưa có ngoại lệ một phần (`TASK_ISSUE_REPORTED`, cần số lượng theo dòng hàng); API đã nhận.


## Đ-43. P15 · Dòng bảng kê, sửa số liệu, chốt kỳ, xuất bảng kê (2026-12-10)

Chủ dự án chốt (plan chi tiết `docs/plan/chi-tiet/P15-doi-soat-chot-ky.md`):

1. **Khoá kỳ (BR-24):** `PeriodClosed`, `PeriodReopened` mang `periodId`, `orderIds`, `tripIds`; `ordering.orders` và `dispatch.trips` thêm `locked_period_ids`. Mở lại một kỳ chỉ bỏ đúng kỳ đó.
2. **Hợp đồng `PAPERWORK_RECEIVED` (BR-23):** dòng chưa có kỳ (`period_id` trống, mục "Chờ chứng từ"); khi văn phòng nhận chứng từ thì xếp kỳ theo ngày nhận, giờ Việt Nam.
3. **Mẫu bảng kê:** có cả `STANDARD` (theo đơn) và `BY_STOP` (theo điểm, thêm cột "Ghi chú dữ liệu"), Excel và PDF; PDF dùng openhtmltopdf (ADR-17).
4. Duyệt các mục bổ sung: `vehiclePlate` trên `TripCompleted`; `unique nulls not distinct` cho kỳ; `MasterdataApi.findPeriodRule`; `GET /corrections?status=`; `POST /reopen-requests/{id}/reject`; `trip_id` của dòng là chuyến cuối; sự kiện đến muộn cho đơn thuộc kỳ đã chốt chỉ ghi cảnh báo, không sửa dòng (từ Đ-68: ghi thành sai lệch thay cho cảnh báo).

Chốt khi hiện thực (trong phạm vi tài liệu, chủ dự án xem lại):

5. Thêm `GET /settlement/awaiting-paperwork` và `GET /settlement/reopen-requests` (`statement.read`) cho màn hình đối soát.
6. Xuất bảng kê qua `export_jobs` như ORD-05. Kỳ đã chốt (kể cả đang chờ mở lại) xuất từ phiên bản hiện hành; kỳ đang mở xuất dòng đang làm việc, ghi "BẢN NHÁP".
7. Ghi ngày khách xác nhận được ở mọi trạng thái kỳ, kiểm `version`, có nhật ký.
8. Đường dẫn ảnh dựng từ biến môi trường `TMS_PUBLIC_URL` (cấu hình `tms.public-url`). PDF dùng phông DejaVu (gói `jasperreports-fonts`) để hiện đúng tiếng Việt.
9. Màn "Sửa số liệu" liệt kê chuyến đã hoàn thành theo ngày chạy (bảng điều phối không mở chuyến đã xong).
10. `OrderCompleted` thêm `paperworkRequired` (`schemaVersion` 2): đơn không cần chứng từ gốc xếp kỳ ngay, không chờ ở hợp đồng `PAPERWORK_RECEIVED` (BR-20, BR-23).
11. Mọi thao tác ghi bảng chiếu, dòng và kỳ của một công ty xếp hàng bằng khoá tư vấn trong giao dịch, để listener chạy song song không ghi đè nhau và không chèn dòng vào kỳ đang chốt.
12. Khi kỳ còn mở, chưa từng chốt và dòng không phải vào muộn, dòng được xếp lại kỳ theo mốc mới nhất (sự kiện có thể đến lệch thứ tự). Duyệt mở lại kỳ thì dựng lại các dòng của kỳ để phiên bản sau không thiếu dữ liệu đến muộn.
13. Duyệt lần sửa số liệu mà giá trị hiện tại đã khác lúc đề nghị thì trả 409 `VERSION_CONFLICT`; Kế toán từ chối và điều phối đề nghị lại.

Chờ chủ dự án quyết (đặc tả chưa nói, mã đang cho phép):

- Ngưỡng `edit.approval_threshold_pct` tính theo từng lần sửa, nên nhiều lần sửa nhỏ liên tiếp không cần Kế toán duyệt. **Đã xử lý ở Đ-69.**
- Được chốt kỳ chưa hết ngày, hoặc còn đơn có chuyến chưa hoàn thành. **Đã xử lý ở Đ-71: được, sau khi xác nhận.**

## Đ-44. P16 · Báo cáo vận hành và giấy vận tải PDF (2026-12-11)

Chủ dự án chốt (plan chi tiết `docs/plan/chi-tiet/P16-bao-cao-giay-van-tai-pdf.md`):

1. **Công thức chỉ số** làm theo bản đề xuất ở tab 2. Chuyến tính vào ngày hoàn thành, đơn vào ngày kết thúc (việc cuối xong), đều theo giờ Việt Nam. Việc giao nhập bù chỉ có ảnh chứng từ được tính là **không đủ** bằng chứng.
2. **"Chuyến trên hệ thống":** hệ thống không có số chuyến khách đối chiếu, nên chỉ hiện số chuyến `COMPLETED`, không hiện tỷ lệ.
3. `groupBy` = `DAY` | `VEHICLE` | `DRIVER` | `CUSTOMER`; chuyến chở nhiều khách tính cho từng khách; chỉ số không chia được theo chiều đang nhóm (km và ngày xe theo khách, ngày xe theo tài xế) để trống.
4. Thêm `GET /reports/operations/export?from=&to=&groupBy=` (`report.export`), tạo ngay trong yêu cầu, `export_jobs.kind = REPORT_XLSX`.
5. Giấy vận tải in trường hiện có, thiếu thì "—"; chuyến `DRAFT` có dòng "BẢN NHÁP", chuyến `CANCELLED` có dòng "CHUYẾN ĐÃ HUỶ". Nhập thông tin công ty và đối chiếu Nghị định 158/2024 là việc trước phát hành.

Chốt khi hiện thực (trong phạm vi tài liệu, chủ dự án xem lại):

6. Thiếu `from`/`to` thì lấy từ đầu tháng tới hôm nay; kỳ tối đa 366 ngày.
7. **Khung giờ của điểm** là phần giao các khung của những việc tại điểm; điểm không đến (`SKIPPED`) không vào mẫu số.
8. **Km hợp lệ** đòi ảnh đồng hồ ở cả lúc xuất phát và lúc kết thúc. **Ngoại lệ** gồm StopIssue, Incident, cờ `odometer_anomaly` và `geofence_mismatch`.
9. **Sử dụng xe** của cả đội = số cặp (xe công ty, ngày có chuyến đã hoàn thành) ÷ (số đầu xe đang dùng × số ngày trong kỳ).
10. **Giao thành công lần đầu:** đơn khách hẹn lại vẫn nằm trong mẫu số và được đếm thêm một cột riêng. **Chứng từ gốc đúng hạn:** đơn chưa đủ 7 ngày mà chưa nhận cũng tính là chưa đúng hạn.
11. Việc và điểm đã làm xong trên chuyến `TRANSFERRED` vẫn tính cho chỉ số bằng chứng, đúng giờ, thời gian chờ. Chuyến này không có `BillableFact` nên thời gian chờ, bốc dỡ tính từ mốc của điểm, cùng công thức với `execution`.
12. Giấy vận tải của chuyến thuê ngoài lấy biển số và tên tài xế của nhà vận tải. Danh sách trường nằm ở `frontend/packages/domain/src/waybill-fields.json`, phía máy chủ có kiểm thử so khớp.
13. **Thời gian điều phối:** lấy lần gửi đầu tiên trong lịch sử gán (thu hồi, từ chối xoá `dispatched_at`). Việc xếp thêm vào chuyến đã gửi tính từ lúc xếp. Xe thuê ngoài tính từ lúc xuất phát. Việc đã gỡ khỏi chuyến không tính.

## Đ-45. P17 · Dọn dữ liệu, xuất dữ liệu tài xế (2026-12-13)

Chủ dự án chốt (plan chi tiết `docs/plan/chi-tiet/P17-hoan-thien.md`):

1. **Quyền xuất dữ liệu một tài xế** là `user.manage` (chỉ Quản trị), không thêm mã quyền mới; ma trận vẫn 5 × 32.
2. **Tuyến giả lập cho dữ liệu 1 năm** nội suy giữa các địa điểm trong danh mục, ghi rõ là giả lập.

Chốt khi hiện thực (trong phạm vi tài liệu, chủ dự án xem lại):

3. **Việc dọn 03:00** do từng phân hệ giữ bảng của mình (`shared`, `identity`, `tracking`, `settlement`, `execution`); không phân hệ nào xoá bảng của phân hệ khác. Việc xoá `provider_raw_samples` chuyển từ job tạo phân vùng 02:00 sang 03:00 cho khớp tab 1. `rate_limit_buckets` xoá hết mỗi lần chạy vì Bucket4j không lưu thời điểm và bộ đếm đầy lại sau tối đa 1 phút.
4. **Hạn lưu phân vùng** (`location_points`, `event_locations`) là chung cho mọi công ty nên lấy hạn dài nhất trong các công ty (`retention.location_months`, `retention.photo_months`). Trước khi xoá phân vùng vị trí, đường đi rút gọn (`ST_Simplify` 20 m trên UTM 48N) của từng chuyến được lưu vào `tracking.trip_tracks`; `drop_location_partition` vẫn từ chối nếu còn chuyến chưa có đường đi.
5. **Cảnh báo "việc dọn không chạy 48 giờ"** dùng số đo `tms.cleanup.runs` (chiều `job=technical`), mức Thường, chỉ `prod`.
6. **Xuất dữ liệu tài xế** nằm ở phân hệ `reporting` (đọc qua các view `reporting.v_driver_data_*`, ngoại lệ JOIN xuyên schema duy nhất); khác view báo cáo, các view này có dữ liệu cá nhân nên thu hồi `SELECT` của `tms_readonly`. Mỗi lần xuất ghi `PERSONAL_DATA_EXPORTED` (`entity_type = Driver`) cùng giao dịch với việc tạo `export_jobs`. File ở `exports/drivers/<companyId>/<jobId>.zip` (bucket `…-proofs`, tự xoá sau 7 ngày, Đ-35).
7. **Cảnh báo dọn dữ liệu chỉ theo dõi `shared`** (một số đo `tms.cleanup.runs{job=technical}`); các job còn lại cùng giờ, cùng nhịp lịch, và hai job phân vùng đã đẩy số đo `job=location`/`event_locations` để thêm cảnh báo riêng khi cần. Chủ dự án xem lại xem một số đo có đủ cho yêu cầu của tab 7 không.
8. **File xuất dữ liệu tài xế chỉ người tạo việc tải được** (`ExportKind.DRIVER_DATA_ZIP` không có quyền xem thay, Đ-29): nếu có nhiều Quản trị, người khác không tải được file của người tạo.

Còn mở:

- **Xoá ảnh S3 quá hạn (`retention.photo_months`, bỏ qua khách có hạn riêng):** `customers.photo_retention_months` đã có nhưng `execution.proofs` không mang khách và `execution` không được gọi `masterdata` (Đ-24); `FileStorage` chưa có thao tác xoá. Đã chốt và làm ở Đ-51 (2026-12-15): chép hạn riêng vào `StopTask` lúc gửi chuyến, việc dọn của `execution` xoá đối tượng S3.

## Đ-46. Sau khảo sát khách hàng: giả định, phạm vi, vai trò (2026-12-14)

Nguồn: `docs/danh-gia/2026-12-14-doi-chieu-khao-sat-khach-hang.md` và `docs/khao-sat/2026-12-quyet-dinh.md`. Chủ dự án giao agent quyết và đã duyệt; **khách chưa xác nhận bằng văn bản**, có biên bản thì đối chiếu và sửa bằng mục Đ mới. Đ-46…Đ-51 là đặc tả trước mã: phần nào chưa hiện thực được ghi kèm phase sẽ làm.

1. **Quy mô:** 7 xe, 7 tài xế, 1 điều phối, 1 bãi, 12–20 chuyến/ngày. Ca ngày 8h–20h, ca đêm 17h–2h. Vietmap cho thiết bị GSHT; kế toán dùng Misa AMIS.
2. **Kéo lên từ giai đoạn 2:** ORD-06 (Đ-49), TRK-04 và PLT-07 (Đ-47), phần thu hồi vỏ pallet của MDM-09 (Đ-50). Tính cước vẫn ngoài phạm vi.
3. **Vai trò:** không đổi ma trận mặc định. Ở cài đặt cho khách này, người điều phối kiêm lập bảng kê được cấp thêm `statement.export` qua màn quản trị vai trò; một người khác giữ vai trò Kế toán để người sửa số liệu không tự duyệt (BR-22).
4. **Phạm vi xem:** chia theo vai trò; không làm phạm vi theo khách hàng; hoãn giới hạn chi nhánh cho đơn và chuyến.
5. **Mã chức năng:** biên bản bàn giao giữa hai xe là DSP-10 (không phải ORD-07).
6. **Misa AMIS:** xuất file nhập liệu theo mẫu của kế toán khách (P25-T02), chờ file mẫu; không kết nối API.

## Đ-48. Sửa cho khớp vận hành: ngày nghiệp vụ, kênh nhận đơn, khoá cài đặt (2026-12-14)

Điểm 1–5 đã hiện thực (P19); điểm 6 (`shift.types`, trang "Giờ ca theo tài xế") đã hiện thực ở P26-T01 (2026-12-16; còn chờ HCNS đối chiếu một tháng với bảng chấm công). Thêm `WECHAT` vào `sourceChannel` bị `oasdiff` coi là phá vỡ v1 vì enum có trong phản hồi; chủ dự án cho qua (2026-12-14): đúng 8 lỗi đó nằm trong `api/oasdiff-err-ignore.txt`, nơi dùng trường này (web quản trị) triển khai cùng máy chủ.

1. **Ngày nghiệp vụ:** khoá `business_day.cutoff_time` (mặc định `"04:00"`, giờ Việt Nam). Thời điểm trước giờ cắt thuộc ngày hôm trước. Áp cho xếp kỳ (BR-23), báo cáo theo ngày (RPT-03), ngày của ca và dữ kiện "Qua đêm" (đếm số lần chuyến còn chạy qua giờ cắt). Kỳ đã chốt không tính lại (BR-24). Đây là cách gần đúng của "ngày bắt đầu ca": ca đêm kéo quá 04:00 sẽ tính sang ngày sau, chấp nhận.
2. **Kênh nhận đơn:** `source_channel` thêm `WECHAT` (migration mới).
3. **Người bốc xếp:** nhập bù và chuyến thuê ngoài bắt buộc gửi `handledBy` cho từng điểm; không còn mặc định `WAREHOUSE`. Sự kiện cũ thiếu giá trị giữ nguyên. Máy chủ bắt buộc với điểm có `TASK_COMPLETED` hoặc `TASK_ISSUE_REPORTED`; điểm chỉ giao thất bại hoặc bỏ qua không có bốc xếp nên không hỏi, dữ kiện của điểm đó vẫn ghi `WAREHOUSE` (không tính phí). *Đ-70 thay ý cuối: không có người bốc xếp thì không ghi dữ kiện.*
4. **Ghép khách:** BR-09 thêm cảnh báo `MAX_CUSTOMERS_PER_TRIP`; khoá `dispatch.max_customers_per_trip` (mặc định 2).
5. **Chứng từ gốc đúng hạn:** khoá `paperwork.on_time_days` (mặc định 1) thay cho 7 ngày cứng.
6. **Giờ ca:** khoá `shift.types` (mặc định `[{"code":"DAY","start":"08:00","end":"20:00","breakMinutes":60},{"code":"NIGHT","start":"17:00","end":"02:00","breakMinutes":60}]`) cho trang "Giờ ca theo tài xế" của RPT-03. Không tính lương. Cách tính (P26-T01): ca xếp vào kiểu có giờ bắt đầu gần giờ mở ca nhất (vòng 24 giờ), nên mọi ca đều có kiểu; giờ làm = (đóng − mở) − nghỉ; chuẩn ca = độ dài ca (qua nửa đêm thì cộng 24 giờ) − nghỉ; vượt chuẩn = phần dương của giờ làm − chuẩn ca. Ngày nghiệp vụ tính theo giờ mở ca và `business_day.cutoff_time`. Ca đang mở chưa có giờ đóng thì đếm riêng, không cộng giờ; ca tự đóng (BR-27) có giờ đóng nên tính như thường. Báo cáo là view `reporting.v_shifts` + `GET /reports/shift-hours` (quyền `report.read`); xuất Excel chưa làm.

## Đ-49. Đơn định kỳ ORD-06 (2026-12-14)

Đã có mã (P21, chi tiết hiện thực ở Đ-53). Phân hệ `order`; dùng quyền `order.write` (ghi) và `order.read` (đọc), không thêm mã quyền.

- **BR-31:** một mẫu sinh tối đa một đơn cho một ngày lấy hàng; chạy lại việc nền không sinh thêm.
- **BR-32:** mẫu tạm dừng, đã lưu trữ, ngoài khoảng hiệu lực, hợp đồng hết hạn hoặc ngày nằm trong `skip_dates` thì không sinh. Đơn sinh ra qua cùng kiểm tra như đơn nhập tay (BR-01, BR-02); lỗi kiểm tra thì ghi lỗi vào lần chạy, hiện trên màn mẫu đơn, không tạo đơn; lần chạy sau thử lại và cập nhật chính dòng đó khi `order_id` còn trống.
- Việc nền hằng giờ, sinh trước `order.recurring_lead_days` ngày (mặc định 1). Sửa mẫu không đổi đơn đã sinh.
- Lịch nghỉ lễ chung chưa có; dùng `skip_dates` của từng mẫu.

```sql
create table ordering.recurring_orders (
  <cột chung>,
  name text not null,
  customer_id uuid not null, contract_id uuid,
  template jsonb not null,              -- thân tạo đơn; khung giờ là giờ trong ngày + lệch ngày
  weekdays smallint[] not null,         -- 1 = Thứ Hai … 7 = Chủ nhật
  valid_from date not null, valid_to date,
  skip_dates date[] not null default '{}',
  paused_at timestamptz, archived_at timestamptz
);
create table ordering.recurring_order_runs (
  <cột chung>,
  recurring_order_id uuid not null references ordering.recurring_orders(id),
  pickup_date date not null,            -- ngày lịch của giờ lấy hàng, không áp giờ cắt ngày
  order_id uuid references ordering.orders(id),
  error_code text,
  unique (recurring_order_id, pickup_date)
);
```

## Đ-53. Hiện thực đơn định kỳ ORD-06: các chi tiết Đ-49 chưa nói (2026-12-15)

Bổ sung cho Đ-49 khi viết P21; không đổi BR-31, BR-32.

- **Mẫu `template`:** thân tạo đơn gồm kênh nhận (`sourceChannel`, mặc định `OTHER`), mã tham chiếu, người yêu cầu, loại xe, hàng, tổng, điểm và dòng hàng. Không có loại đơn `RETURN`. Mỗi điểm có `windowFrom`/`windowTo` dạng `{time "HH:mm", dayOffset}`: giờ Việt Nam, `dayOffset` là số ngày sau ngày lấy hàng; điểm lấy đầu tiên phải có `dayOffset = 0` để `pickup_date` đúng ngày lấy hàng.
- **Nguồn đơn:** không thêm giá trị `source_channel`. Đơn sinh từ mẫu mang kênh trong mẫu; nhận ra bằng `recurring_order_runs.order_id`. `OrderSummaryView` thêm `recurringOrderId` (cộng thêm) để danh sách và chi tiết đơn đánh dấu "Định kỳ". Bảng điều phối chưa đánh dấu (cần thêm mã mẫu vào `OrderCreated` và bản sao ở `dispatch`; để việc sau).
- **Hợp đồng hết hạn:** ghi vào dòng lần chạy mã `CONTRACT_EXPIRED`, không tạo đơn, lần sau thử lại (cùng đường với lỗi BR-01/BR-02, để điều phối thấy trên màn mẫu). `MasterdataApi.contractActiveOn(companyId, contractId, date)`: chưa lưu trữ và `valid_from ≤ date ≤ valid_to`. Mã lỗi của lần chạy là mã đầu tiên của lỗi kiểm tra (vd. `PICKUP_REQUIRED`).
- **Người tạo đơn sinh tự động:** `created_by` là người tạo mẫu. Mỗi cặp (mẫu, ngày) chạy một giao dịch riêng.
- **Lúc lưu mẫu** chạy cùng kiểm tra BR-01/BR-02 trên một đơn mẫu (ngày `valid_from`), nên lỗi hiện ngay chứ không đợi tới lúc sinh.
- **API thêm:** `GET /recurring-orders/{id}`. `GET /recurring-orders?includeArchived=`. Khoá `order.recurring_lead_days` (0…14) đã seed.
- Sửa: tab 1, tab 4, tab 0.

## Đ-47. Theo dõi đơn (TRK-04) và thông báo cho khách (PLT-07) (2026-12-14)

Đã hiện thực ở P22 (xem Đ-54), trừ Zalo ZNS chờ Zalo OA. Kênh và chiều gọi theo ADR-28. Phân hệ `notification`.

- **Sự việc gửi cho khách hàng hợp đồng:** đã lấy hàng, đã giao (kèm đường dẫn), giao không được, bảng kê tháng sẵn sàng. Không gửi người nhận hàng; không có "xe sắp đến". Bật/tắt và danh sách email theo từng khách, mặc định **tắt**.
- **Đường dẫn:** `GET /t/{code}` (ngoài `/api`), trang HTML dựng ở máy chủ; mã ngẫu nhiên ≥ 128 bit; giới hạn 30 lần/phút/IP; hết hạn sau `tracking_link.expire_days` (mặc định 7) ngày kể từ khi đơn kết thúc; thu hồi được; hết hạn, thu hồi, không tồn tại đều 404.
- **Vị trí xe:** "điểm kế tiếp" là điểm chưa xong có thứ tự nhỏ nhất (theo thứ tự thực tế nếu tài xế đã đổi) trong `TripStopPlanChanged` mới nhất; chuyến không còn `IN_PROGRESS` thì không hiện vị trí.
- **Ảnh:** chỉ bằng chứng `kind = PHOTO`; không hiện chữ ký, ảnh biên bản.
- **Tin "đã lấy hàng":** không gửi cho đơn loại `RETURN` (việc lấy của đơn trả gắn vào chuyến tự `DONE`, Đ-17); `OrderCreated` đã mang loại đơn.
- **Hiện:** mã đơn, trạng thái đơn và từng điểm của chính đơn đó, khung giờ, giờ đến và xong (hiện sau khi việc kết thúc, vì không có sự kiện lúc xe đến), ảnh giao hàng sau khi giao; vị trí xe chỉ khi điểm kế tiếp của chuyến thuộc đơn này. Không hiện điểm, hàng của đơn khác, tên và số điện thoại tài xế, chữ ký, tên người nhận.
- **Dữ liệu:** `notification` giữ bản chiếu từ sự kiện (ADR-22). `OrderCreated`, `OrderUpdated` thêm mã đơn và các điểm `{orderPointId, type, seq, locationName, windowFrom, windowTo}`; `PeriodClosed` thêm `customerId`; sự kiện mới `TripStopPlanChanged` (`dispatch`, phát khi chuyến đổi trạng thái, đổi điểm hoặc thứ tự điểm kể cả do tài xế đổi, hay một điểm kết thúc hoặc bị bỏ qua: `tripId`, `tripStatus`, `vehicleId`, `stops [{stopId, seq, orderIds, finished}]`); `notification` nhận thêm `OrderStatusChanged` (trạng thái và lúc đơn kết thúc; `OrderCompleted`, `OrderCancelled` không cần nghe, Đ-54); sự kiện mới `CustomerNotificationSettingsChanged` (`masterdata`). Thêm trường là thay đổi cộng thêm, có `schemaVersion`.
- **Gửi một lần:** duy nhất theo `(event_id, recipient, channel)`.

```sql
create table notification.customer_notification_settings (
  customer_id uuid primary key, company_id uuid not null,
  email_enabled boolean not null default false,
  emails text[] not null default '{}', events text[] not null default '{}',
  updated_at timestamptz not null default now()
);
create table notification.tracking_links (
  <cột chung>,
  order_id uuid not null, code text not null unique,
  expires_at timestamptz, revoked_at timestamptz
);
create table notification.tracked_orders (          -- bản chiếu từ sự kiện
  order_id uuid primary key, company_id uuid not null,
  customer_id uuid not null, order_code text not null,
  order_type text not null,
  status text not null, points jsonb not null,
  trip_id uuid, vehicle_id uuid,
  next_stop_is_own boolean not null default false,  -- tính lại mỗi lần nhận TripStopPlanChanged
  finished_at timestamptz,                          -- lúc đơn kết thúc, gốc tính hạn đường dẫn (Đ-54)
  plan_at timestamptz,                              -- lúc của TripStopPlanChanged đã áp, bỏ sự kiện cũ đến muộn (Đ-54)
  updated_at timestamptz not null default now()
);
create table notification.outbound_messages (
  <cột chung>,
  event_id uuid not null, order_id uuid, period_id uuid,
  channel text not null check (channel in ('EMAIL','ZALO_ZNS')),
  recipient text not null,
  status text not null check (status in ('PENDING','SENT','FAILED')),
  error_code text, sent_at timestamptz,
  unique (event_id, recipient, channel)
);
```

Nguồn cấu hình ở `masterdata`, bảng ở `notification` là bản sao:

```sql
alter table masterdata.customers
  add column notification_email_enabled boolean not null default false,
  add column notification_emails text[] not null default '{}',
  add column notification_events text[] not null default '{}';
```

- Tin gửi ra ngoài giữ 12 tháng; việc dọn 03:00 của `notification` xoá tin quá hạn, đường dẫn đã hết hạn hơn 90 ngày và bản chiếu đơn đi kèm.

## Đ-50. Thu hồi vỏ pallet (một phần MDM-09) (2026-12-14)

Đã hiện thực phần P25-T01 (2026-12-15): cờ trên khách (`palletReturnRequired` ở API khách; PUT không gửi thì giữ giá trị cũ), chép lúc gửi chuyến, kiểm BR-33 ở `dispatch` (`TaskProofPolicy.validatePallets`, kể cả nhập bù và `DONE_WITH_ISSUES`), `StopTaskCompleted` mang hai số, bảng kê thêm ba cột "Pallet giao", "Vỏ pallet thu về", "Chênh lệch vỏ" **chỉ khi** bảng kê có điểm mang số pallet (mẫu của khách khác không đổi). Việc **lấy** không có số pallet. Chưa làm: danh sách chênh lệch theo khách/tài xế ở `reporting` (tuỳ chọn).

- **BR-33:** việc giao của khách bật "thu hồi vỏ pallet" chỉ hoàn thành khi có số pallet giao và số vỏ thu về (số nguyên ≥ 0; thu về 0 hợp lệ), kể cả khi việc kết thúc `DONE_WITH_ISSUES`. Thiếu thì chặn (`PROOF_REQUIRED`).
- `alter table masterdata.customers add column pallet_return_required boolean not null default false;`
- `dispatch.stop_tasks` thêm `pallet_return_required boolean not null default false` (chép lúc gửi chuyến, như BR-12), `pallets_delivered int`, `pallets_returned int`.
- Payload `TASK_COMPLETED` và `TASK_ISSUE_REPORTED` thêm `palletsDelivered`, `palletsReturned` (tuỳ chọn, thay đổi cộng thêm; nhập bù nhập được). `StopTaskCompleted` mang hai số này; bảng kê của khách đó thêm cột giao, thu, chênh lệch. Không theo dõi công nợ vỏ luỹ kế.

## Đ-51. Hạn lưu ảnh riêng theo khách (gỡ điểm còn mở của Đ-45) (2026-12-14)

Đã hiện thực (P26-T04, 2026-12-15). Cách làm: `dispatch.stop_tasks.photo_retention_months` chép lúc gửi chuyến (`TripPlanning.copyProofRequirements`); `DispatchApi.photoRetentionOverrides` và `stopTasksPastShortRetention` cho `execution` đọc hạn riêng; job `ProofObjectRetentionJob` (03:05, ShedLock `execution.proofObjectRetention`) xoá đối tượng S3 rồi ghi `execution.proof_purges` (bảng chỉ ghi thêm, vì `proofs` cấm UPDATE); hạn riêng dài hơn hạn chung thì giữ, ngắn hơn thì xoá sớm (tính từ lúc chụp, hoặc lúc hoàn thành việc với hạn ngắn); S3 lỗi thì không ghi `proof_purges` và thử lại đêm sau; `FileStorage.deleteObject` mới (IAM của máy đã có `s3:DeleteObject`, bucket bật versioning nên bản cũ còn 30 ngày). Việc ảnh cũ trước khi có cột này (hạn riêng trống) dùng hạn chung.

- `dispatch.stop_tasks.photo_retention_months smallint` chép từ khách lúc gửi chuyến (ADR-22); trống thì dùng `retention.photo_months`.
- Việc dọn của `execution` (đọc hạn qua `DispatchApi`) xoá **đối tượng S3** của ảnh quá hạn; `FileStorage` thêm thao tác xoá. Dòng `execution.proofs` giữ nguyên (chỉ ghi thêm).

## Đ-52. Khoá công khai VAPID lấy lúc chạy (2026-12-14)

- Một gói phát hành dùng cho cả `staging` và `prod`, nên khoá không nhúng vào PWA lúc build (bỏ `VITE_VAPID_PUBLIC_KEY`).
- `GET /driver/bootstrap` thêm `vapidPublicKey` (thay đổi cộng thêm); không có khi máy chủ chưa cấu hình, lúc đó ứng dụng không hiện nút bật thông báo.
- Sửa: tab 4, tab 5.

## Đ-54. Hiện thực TRK-04 và PLT-07: các chi tiết Đ-47 chưa nói (2026-12-15)

Chốt khi làm P22 (đề xuất trong kế hoạch chi tiết, chủ dự án cho làm; sửa lại nếu khách không đồng ý).

- **Tên điểm trên trang theo dõi:** `locationName` của `OrderPointInfo` là `address_text` của điểm (chữ nhập trên đơn); điểm chỉ có địa điểm danh mục thì để trống và trang hiện "Điểm lấy hàng 1", "Điểm giao hàng 2". `order` không gọi `masterdata` thêm chỉ để lấy tên.
- **Điểm trong sự kiện:** `OrderCreated` và `OrderUpdated` mang các điểm ở lượt mới nhất (`OrderPointInfo`: `orderPointId, type, seq, locationName, windowFrom, windowTo`), bỏ điểm đã huỷ. `OrderUpdated` thêm `code`. Hai sự kiện này chưa có `schemaVersion` nên không tăng.
- **Trạng thái và lúc đơn kết thúc** lấy từ `OrderStatusChanged` (phát ở mọi lần đổi, kể cả huỷ và kết thúc), nên `notification` không nghe thêm `OrderCompleted`, `OrderCancelled` (trùng dữ liệu). `tracked_orders` thêm cột `finished_at` làm gốc tính hạn đường dẫn.
- **Đường dẫn tạo lười:** một đơn có tối đa một đường dẫn đang hiệu lực; tạo khi điều phối bấm sao chép (`POST /tracking-links`) hoặc khi cần gửi email "đã giao". `expires_at` trống cho tới khi đơn kết thúc; lúc đó là `finished_at + tracking_link.expire_days`. Đường dẫn tạo sau khi đơn đã kết thúc tính hạn từ `finished_at`.
- **Tin "đã lấy hàng"** gửi một lần cho mỗi đơn, khi việc `PICKUP` đầu tiên của đơn kết thúc.
- **Phát `TripStopPlanChanged`:** `dispatch` nghe chính các sự kiện chuyến và việc tại điểm của mình, gom theo giao dịch và phát một lần cho mỗi chuyến ngay trước khi commit. Tài xế đổi thứ tự điểm phát tín hiệu nội bộ `TripPlanTouched` (không phải sự kiện giữa phân hệ). `seq` trong sự kiện là thứ tự thực tế nếu có, ngược lại thứ tự kế hoạch; điểm "đã kết thúc" là điểm không còn ở `PENDING, EN_ROUTE, ARRIVED, IN_SERVICE`.
- **Sự kiện đến sớm hoặc đảo thứ tự:** listener chạy bất đồng bộ nên `OrderStatusChanged`, `OrderUpdated`, `StopTaskCompleted` có thể đến trước `OrderCreated`; chưa có bản chiếu thì bỏ qua và không ghi là đã xử lý. `TripStopPlanChanged` cũ hơn kế hoạch đã áp (`tracked_orders.plan_at`) bị bỏ. `finished_at` là lần đầu đơn vào trạng thái cuối, đổi giữa hai trạng thái cuối không dời mốc; đơn mở lại thì xoá.
- **`schemaVersion`:** `TripStopPlanChanged` và `CustomerNotificationSettingsChanged` mang toàn bộ trạng thái nên không cần `schemaVersion`; thêm trường sau này là thay đổi cộng thêm.
- `CustomerNotificationSettingsChanged` chỉ được phát từ `UpdateCustomerNotificationSettingsUseCase` (PR D, cùng giao dịch với bản ghi kiểm toán `CUSTOMER_NOTIFICATION_SETTINGS_UPDATED`, chỉ ghi số địa chỉ, không ghi địa chỉ); bảng `customer_notification_settings` là bản sao nên không xoá khi lưu trữ khách.
- **Đơn tạo trước khi tính năng chạy** không có bản chiếu nên không có đường dẫn và không có email.
- **Trang theo dõi:** dựng bằng Thymeleaf trong cùng JAR, không dùng View của Spring MVC; mã 22 ký tự base62 (như `/p/`); hạn đường dẫn ghi vào `tracking_links.expires_at` khi đơn kết thúc (`OrderStatusChanged` terminal) và xoá khi đơn mở lại; hạn đã thấy ở `GET /t/{code}` qua điều kiện `expires_at is null or expires_at > now`. Tên điểm không có thì trang hiện loại và thứ tự điểm. Giới hạn 30 lần/phút theo IP, và theo mã chỉ tính khi mã có thật. Vị trí xe lấy qua `TrackingApi.latestPosition` (chỉ toạ độ và lúc ghi). Liên kết bản đồ dùng Google Maps (không dùng tile OSM).
- **Còn lại sau PR B:** `Content-Security-Policy` và `Referrer-Policy` ở Caddy (khối `header` toàn site) ghi đè giá trị của ứng dụng; chính sách của Caddy đã đủ chặt cho trang này (không có script). Chỉ số ảnh `/t/{code}/photos/{n}` là vị trí trong danh sách ảnh theo thứ tự điểm, nên ảnh về muộn ở điểm trước có thể đổi chỉ số; đường dẫn ảnh là để xem tức thời, không để lưu. Vị trí xe hiện kèm lúc ghi, chưa ẩn khi quá cũ. Thu hồi đường dẫn đã thu hồi trả `VERSION_CONFLICT`.
- **Email (PR C):** `OutboundMessageSender` có ba bản: `none` (ghi `FAILED`/`NOT_CONFIGURED`), `memory`, `SesEmailSender` (`tms.mail.sender`). Tin gửi từ listener trong giao dịch của sự kiện: ghi `PENDING` (khoá duy nhất chặn gửi lại), gửi, đổi `SENT`/`FAILED` với `error_code` ngắn của SES; thư bị trả về chưa ghi nhận (ADR-28). API `GET /outbound-messages?orderId=` che địa chỉ nhận (`a***@domain`). Mọi tin theo đơn kèm đường dẫn theo dõi; `STATEMENT_READY` không kèm đường dẫn. Việc dọn 03:00 xoá tin quá 12 tháng, đường dẫn hết hạn hoặc thu hồi quá 90 ngày và bản chiếu đơn không còn đường dẫn. Terraform: `ses.tf` (identity, DKIM, MAIL FROM, SPF, DMARC) và quyền `ses:SendEmail` giới hạn theo identity và địa chỉ gửi. Vì `PENDING` và việc gửi nằm cùng một giao dịch, tiến trình chết giữa chừng thì cả hai cùng lùi và sự kiện phát lại sẽ gửi lại (ít nhất một lần), nên không có hàng `PENDING` kẹt. Gửi SES đồng bộ trong giao dịch listener (chạy bất đồng bộ so với giao dịch gốc) được chấp nhận ở quy mô 7 xe; tách ra khi số tin lớn. Báo cáo DMARC gửi về `alarm_email`; đổi khi hộp thư này quá tải. Tab 7: địa chỉ email không bao giờ vào log, API chỉ trả bản che.
- **Cấu hình và giao diện (PR D):** `GET`/`PUT /customers/{id}/notification-settings` (`masterdata.read`/`masterdata.write`) đọc ghi ba cột `notification_*` của `customers`; tối đa 5 địa chỉ, chuẩn hoá chữ thường và bỏ trùng, bật email thì cần ít nhất một địa chỉ, sự việc chỉ nằm trong bốn giá trị của `MessageKind`; sai thì 422 `VALIDATION_FAILED`. `version` là của dòng khách hàng, nên lưu cấu hình làm tăng phiên bản và một biểu mẫu sửa khách đang mở sẽ gặp 409 `VERSION_CONFLICT` (chấp nhận được). Nút "Sao chép đường dẫn" (chi tiết đơn và bảng điều phối) luôn gọi `POST /tracking-links` vì thao tác này idempotent, rồi chép câu "An Logistics: theo dõi đơn {mã} tại {url}"; trình duyệt chặn clipboard thì hiện hộp thoại để chép tay. Playwright `tracking-notify.spec.ts` dùng hộp thư giả của hồ sơ `local` qua `/outbound-messages`.
- Sửa: tab 4, tab 3, tab 6, tab 7, tab 8.

## Đ-55. Kênh APNs cho vỏ iOS: `identity.push_subscriptions` thêm `channel` (2026-12-15)

**Vênh:** P23-T03 cần gửi thông báo tới ứng dụng iOS (vỏ Capacitor, ADR-27) bằng APNs, nhưng bảng đăng ký chỉ có `endpoint`, `p256dh`, `auth` của Web Push.

- Cột mới `channel text not null default 'WEB_PUSH' check (channel in ('WEB_PUSH','APNS'))` và `apns_token text`; `endpoint`, `p256dh`, `auth` thôi `not null`. Ràng buộc `ck_push_subscriptions_channel_fields`: `WEB_PUSH` thì cả ba cột Web Push có giá trị và `apns_token` rỗng; `APNS` thì ngược lại. Chỉ mục duy nhất một phần trên `apns_token`. Migration `V202612151300__identity_push_subscriptions_add_channel.sql`; DDL ở Đ-05 giữ nguyên làm lịch sử.
- `POST /driver/push-subscriptions` nhận thêm `channel` (bỏ trống là `WEB_PUSH`, nên ứng dụng cũ không đổi) và `apnsToken`. `APNS` mà `apnsToken` không phải chuỗi thập lục phân 64–200 ký tự: 422 `APNS_TOKEN_INVALID`; `WEB_PUSH` thiếu khoá: 422 `KEYS_REQUIRED`. Mỗi thiết bị vẫn một đăng ký, bất kể kênh.
- `PushSender` có thêm `supports(channel)`; `PushDeliveryListener` chọn bản gửi theo kênh của từng đăng ký. Một tài xế có cả Web Push và APNs nhận đúng một thông báo mỗi kênh. Đăng ký thuộc kênh chưa cấu hình bị bỏ qua có log, không xoá.
- `ApnsPushSender` dùng HTTP/2 và JWT ES256 sẵn có trong JDK (không thêm thư viện), bật bằng `tms.push.apns.enabled=true`; APNs trả `410`, hoặc `400 BadDeviceToken`, thì xoá đăng ký. Nội dung vẫn `{type, tripId, title}` (tab 5).
- Cấu hình `tms.push.apns.*` (khoá `.p8` một dòng PKCS#8 base64, Key ID, Team ID, bundle id) lấy từ SSM qua `render-env.sh`. Không có bản giả APNs ở prod ngoài bản `memory` chung của `tms.push.sender`.
- Mã APNs là định danh thiết bị: không ghi log, không vào cache (tab 7). Sửa: tab 4, tab 5, tab 6, tab 7, tab 8; `api/openapi.yaml`.

## Đ-56. Giờ bảo trì và sao lưu theo ca thật (2026-12-15)

Nguồn: khảo sát câu 51, 66 (ca ngày 8h–20h, ca đêm 17h–2h; giờ cần ổn định nhất 8h–21h). Quyết định tạm của chủ dự án, khách chưa xác nhận.

1. **Khung triển khai và bảo trì chính thức: 03:00–06:00 giờ Việt Nam** (trước là 22:00–05:00, trùng ca đêm). `deploy-window.sh` vẫn **chặn** ngoài khung (không chỉ cảnh báo) và vẫn cho vượt khung khi vá lỗi nghiêm trọng kèm lý do; giữ cơ chế chặn đã có để không hạ một kiểm soát đang chạy.
2. **Sao lưu full (chủ nhật) và differential (các ngày khác) dời từ 02:00 sang 03:30.** Việc dọn dữ liệu chạy 03:00 (Đ-45) nên không dùng 03:00; 03:30 vẫn trong khung bảo trì. Tạo phân vùng 02:00 (tab 1) giữ nguyên (nhẹ). Snapshot ổ đĩa DLM 01:00 giữ nguyên (đổi giờ là việc Terraform riêng, chưa `apply`).
3. Triển khai gặp sao lưu đang chạy vẫn chờ khoá `.backup.lock` tối đa 10 phút (`deploy.sh`), nên không đụng nhau.
4. Với khách: RPO 15 phút, RTO 4 giờ; ứng dụng tài xế vẫn lưu thao tác khi máy chủ ngừng. RTO ngắn hơn trong 8h–21h cần ADR mới (máy dự phòng) và chi phí.
5. ADR-10 còn câu "khả dụng trong khung 5:00–22:00": không sửa ADR; Đ-56 thay cho phần giờ.

Sửa: tab 8, `infra/bin/deploy-window.sh`, `infra/systemd/tms-backup-*.timer`, `docs/runbooks/deploy.md`, `.github/workflows/deploy-prod.yml`.

## Đ-57. Làm lại giao diện web điều phối và app tài xế (2026-12-16)

Chủ dự án duyệt thiết kế `docs/superpowers/specs/2026-12-16-uiux-admin-driver-design.md`. Không đổi API, CSDL, quyền hay luật nghiệp vụ.

- **App tài xế:** thanh dưới `Chuyến` / `Ca của tôi` / `SOS`; SOS vẫn giữ 2 giây. Khung báo đã ghi SOS có thêm nút "Đã hiểu" để không che màn hình mãi; số trực vẫn gọi được ở `Ca của tôi`. "Đăng xuất", "Kết thúc ca", chia sẻ vị trí chuyển sang `Ca của tôi`; "Đồng bộ ngay" nằm ở dải đồng bộ. Chế độ chữ to 20 px (tab 5) được hiện thực, lưu trên máy.
- **Web điều phối:** trang chủ hiện số liệu theo quyền (`trip.read`, `fleet.read`, `report.read`) bằng API sẵn có; bảng điều phối dùng thẻ cho chuyến trong ngày; thao tác phụ trên dòng nằm trong menu "Thêm thao tác"; thanh lưu dính đáy ở biểu mẫu đơn.
- **Font:** Be Vietnam Pro và Barlow Condensed đóng gói qua `@fontsource`, không tải từ CDN.
- Sửa: tab 5.

## Đ-58. Chỉnh màu, icon và bố cục giao diện (2026-12-16)

Bổ sung cho Đ-57, không đổi API, CSDL, quyền hay luật nghiệp vụ. Chủ dự án bỏ bản đầu (gradient, xanh than đậm, viền màu) vì trông giả.

- **Màu:** nền trung tính `#F6F7F9`, chữ `#1F2933`, một màu nhấn `#2F6690`, khung `brand` `#2B3F55`; không gradient, không bóng đổ đậm. Màu xanh lá, vàng, đỏ chỉ dùng cho trạng thái. Vàng biển số chỉ còn ở biển số và điểm "đang ở đây" trên trục.
- **Icon:** web điều phối dùng bộ outlined của Ant Design cho tiêu đề trang, khối số liệu và nút chính; app tài xế dùng SVG nét mảnh đóng sẵn trong mã. Icon luôn đi kèm chữ.
- **Web điều phối:** thanh bên nền trắng; trang đăng nhập chia hai nửa; lịch xe và việc cần xử lý đứng cạnh nhau từ 1360 px; mã và ngày giờ không gãy dòng.
- **App tài xế:** chuyến đang chạy có viền màu nhấn; thanh dưới có icon kèm chữ.

---

## Đ-59. Lọc nhật ký theo hành động và lọc chứng từ theo mã đơn, ngày (2026-12-18)

**Vênh:** giao diện thêm ô lọc "Hành động" ở nhật ký, "Mã đơn" và "Từ ngày – Đến ngày" ở chứng từ gốc, nhưng tab 4 không có tham số tương ứng nên trình duyệt chỉ lọc trang đang xem: bản ghi ở trang khác bị coi như không có.

**Chốt:** thêm tham số (chỉ thêm, `/api/v1` giữ tương thích), quyền không đổi.

- `GET /audit-log?action=`: khớp đúng mã hành động; chỉ thu hẹp thêm, không nới phạm vi của `audit.read.settlement`.
- `GET /paperwork?orderCode=`: khớp một phần mã đơn, không phân biệt hoa thường. `documents` hỏi `OrderApi` danh sách đơn, không JOIN sang `ordering`.
- `GET /paperwork?from=&to=`: theo `created_at` của bản ghi chứng từ (sinh khi tạo đơn), vì đơn chưa thu chưa có ngày thu hay ngày nhận.

## Đ-60. Các quyết định ngày 2026-12-22 sau đợt rà soát (2026-12-22)

Nguồn: chủ dự án trả lời 11 câu hỏi của đợt rà soát ([danh sách](improvement-plan/00-overview.md#decisions-taken)). Mục này là đặc tả trước mã: ở tab 2 và tab 5, phần mới ghi "Chưa hiện thực (Đ-60, ENG-xxx)" đứng sau luật đang chạy. Task ENG-xxx khi làm xong thì thay câu cũ, bỏ dấu đó và cập nhật bảng dưới; không mở mục Đ mới cho cùng một quyết định. Tên cột, endpoint, loại việc và khoá cài đặt do task đó chốt.

**Đã chốt** nghĩa là chủ dự án quyết xong. **Tạm quyết** nghĩa là làm theo hướng này, nhưng vai trò ghi ở cột bên còn phải xác nhận bằng văn bản; khác đi thì sửa ở mục này và ở tab.

| Mã | Quyết định | Trạng thái | Người xác nhận | Nơi ghi | Task |
| --- | --- | --- | --- | --- | --- |
| DEC-02 | Điểm bị bỏ qua khi chuyến kết thúc: về chờ điều phối, kèm việc cần xử lý, không tính là giao thất bại | Đã chốt 2026-12-22 | Chủ dự án | Tab 2 (trạng thái điểm), tab 5 | ENG-011 |
| DEC-03 | SOS ngoài ca: luôn nhận, đánh dấu ngoài ca, không kèm vị trí | Đã chốt 2026-12-22; đã hiện thực, chi tiết ở Đ-66 | Chủ dự án | BR-28, tab 5 | ENG-013 |
| DEC-04 | Chốt kỳ: chỉ sự kiện chưa xử lý xong mới chặn; loại vướng mắc khác xác nhận riêng, ghi nhật ký | Tạm quyết 2026-12-22 | Kế toán | BR-24 | ENG-403 đến ENG-406 |
| DEC-05 | Giao lại sau khi kỳ đầu đã chốt: dòng bổ sung ở kỳ kế tiếp | Tạm quyết 2026-12-22 | Kế toán | BR-23 | ENG-407, ENG-408 |
| DEC-06 | Ngưỡng duyệt cộng dồn từ giá trị gốc hoặc lần duyệt gần nhất; đổi sang ngày nghiệp vụ khác luôn cần duyệt | Tạm quyết 2026-12-22 | Kế toán | BR-22 | ENG-409, ENG-410 |
| DEC-07 | Huỷ chuyến còn hàng trên xe: được, sau cảnh báo khuyên chuyển chuyến; mỗi đơn đã lên hàng một việc | Tạm quyết 2026-12-22 | Điều phối | BR-06 | ENG-202 |
| DEC-08 | "Hàng chưa sẵn sàng" là lấy hàng thất bại do khách hàng, hẹn lấy lại được; phí chờ DEC-13 | Tạm quyết 2026-12-22 | Khách | BR-13 | ENG-203 |
| DEC-09 | Tạm ngưng tài xế có hiệu lực ngay; mỗi chuyến còn mở một việc | Đã chốt 2026-12-22 | Chủ dự án | BR-08 | ENG-304 |
| DEC-10 | Mức báo ban đầu: chưa nhận 60 phút trước giờ dự kiến; chưa chạy 15 phút sau; còn 30 phút khung giờ mà chưa đến. Là ước lượng, xem lại sau vài tuần chạy thử | Tạm quyết 2026-12-22 | Điều phối | BR-29 | ENG-302, ENG-303 |
| DEC-12 | Tính cước nằm ngoài bản phát hành đầu; hệ thống chỉ hiện số lượng | Tạm quyết 2026-12-22 | Khách | Đ-46 điểm 2 (không đổi) | ENG-416 đến ENG-418, ENG-515 |
| DEC-19 | Ca tự đóng kết thúc ở lần hoạt động cuối được ghi nhận; có thể thiếu đoạn chạy về bãi | Đã chốt 2026-12-22 | Chủ dự án | BR-27 | ENG-115 |

**Tạm quyết từ trước, khách cũng chưa xác nhận:**

| Nội dung | Người xác nhận | Nơi ghi |
| --- | --- | --- |
| Cắt ngày nghiệp vụ lúc 04:00 | Khách | BR-23, Đ-48 |
| Phát hành đầu bằng PWA, lên kho ứng dụng sau | Khách | ADR-27 |
| Báo cho khách bằng email và đường dẫn sao chép; Zalo ZNS để sau | Khách | ADR-28, Đ-47 |
| Quy mô, vai trò, phạm vi xem và các phần còn lại của Đ-46 đến Đ-51 | Khách | Đ-46 đến Đ-51 |

**Còn mở.** Task liên quan giữ `BLOCKED` tới khi có câu trả lời. Hạn trả lời chung là **15/01/2027**, chủ dự án định ngày 2026-12-23.

| Mã | Cần gì | Người trả lời | Hạn | Task chờ |
| --- | --- | --- | --- | --- |
| DEC-01 | Tài khoản AWS, tên miền, ngân sách, cho phép `apply` | Chủ dự án | 15/01/2027 | ENG-005 |
| DEC-11 | Người trực SOS, người thay, số đường dây nóng (số điện thoại không ghi vào repo) | Khách | 15/01/2027 | ENG-015 |
| DEC-13 | Thời gian chờ miễn phí, phí huỷ muộn, phí chuyến đi không, chia km giữa các đơn ghép | Khách | 15/01/2027 | ENG-414, ENG-415 |
| DEC-14 | Nhà cung cấp GSHT, tài liệu API, tài khoản | Khách | 15/01/2027 | ENG-307, ENG-308 |
| DEC-15 | Chi phí bản sao lưu ngoài tài khoản AWS | Chủ dự án | 15/01/2027 | ENG-508 |
| DEC-16 | Bảng hạng GPLX, trường của giấy vận tải, hạn lưu, nơi đặt dữ liệu | Tư vấn pháp lý; riêng nơi đặt dữ liệu cần thêm khách đồng ý bằng văn bản | 15/01/2027 | ENG-512 |
| DEC-17 | File mẫu nhập liệu Misa AMIS | Khách (kế toán) | 15/01/2027 | ENG-419 |
| DEC-18 | Danh sách khách hàng, địa điểm, xe, tài xế, tuyến cố định | Khách | 15/01/2027 | ENG-210, ENG-211 |
| DEC-20 | Chi nhánh thứ hai, hồ sơ khiếu nại, gợi ý gán xe: có cần không, khi nào. Mặc định: chưa cần | Khách | 15/01/2027 | ENG-701 đến ENG-704 |
| DEC-21 | Khoá Vietmap và bản đồ nền đã đăng. Chủ dự án cho làm trước với bộ giả (2026-12-26, Đ-75) | Chủ dự án | 15/01/2027 | Thử ENG-209 trên dữ liệu thật |
| – | Người giữ từng vai trò; đầu mối và nhóm nghiệm thu | Khách | 15/01/2027 | Tạo tài khoản `prod`, nghiệm thu |
| – | Zalo Official Account đã xác thực | Khách | 15/01/2027 | Kênh Zalo ZNS (ADR-28) |

## Đ-61. Cô lập lỗi từng sự kiện tài xế (2026-12-22)

**Vênh:** Đ-02 coi `REJECTED` luôn là lỗi của ứng dụng, và một lỗi bất ngờ ở một sự kiện làm cả lô trả `500` dù các sự kiện trước đã lưu. Ứng dụng gửi lại mãi cùng một lô (ENG-010, EP-003-T03).

**Chốt cho `POST /api/v1/driver/events:batch`:**

1. Mỗi sự kiện được đọc, kiểm tra và xử lý riêng. Sự kiện sai định dạng hoặc có trường lạ: `REJECTED` với `reasonCode` `MALFORMED_REQUEST`; thiếu trường bắt buộc: `VALIDATION_FAILED`. Không đọc được `eventId` thì không trả được kết quả cho sự kiện đó, nên cả yêu cầu nhận `400 MALFORMED_REQUEST`.
2. Lỗi tạm thời dừng lô và trả `503 SERVICE_UNAVAILABLE` kèm `Retry-After`: mất kết nối hoặc hết kết nối cơ sở dữ liệu, chờ khoá quá hạn, deadlock, khoá lạc quan, kho ảnh không dùng được. Sự kiện đã lưu trước đó trả `DUPLICATE` ở lần gửi lại. Lỗi xảy ra trước khi vào xử lý lô (đọc phiên đăng nhập) vẫn là `500`; ứng dụng cũng chờ rồi gửi lại, không mất sự kiện nào.
3. Lỗi khác: hoàn tác riêng sự kiện đó, trả `REJECTED` với `reasonCode` `INTERNAL_ERROR`, xử lý tiếp các sự kiện sau. Đây là `REJECTED` duy nhất không phải lỗi của ứng dụng.
4. Mọi `REJECTED` vẫn đếm ở `tms.driver_events.received{result=REJECTED}` (cảnh báo tab 8 không đổi). Lỗi máy chủ đếm thêm ở `tms.driver_events.internal_errors`; log chỉ có mã sự kiện và tên lớp lỗi.
5. `PhoneLocationsRecorded` mang chính `eventId` của sự kiện `LOCATION_SAMPLES`, nên gửi lại cùng lô không ghi điểm vị trí hai lần.
6. Kho tệp trả `401`, `403`, `408`, `429`, `5xx` hoặc không trả lời thì coi là tạm thời, ở mọi endpoint. `403` là quyền của máy chủ, không phải lỗi của ảnh.

## Đ-62. Bàn giao sự kiện tài xế không gửi được (2026-12-23)

**Vênh:** sự kiện bị `REJECTED` hoặc bị cách ly chỉ nằm trên điện thoại. Văn phòng không biết, và một sự kiện như vậy chặn đăng xuất mãi (ENG-102, EP-004-T02).

**Chốt cho `POST /api/v1/driver/events/undeliverable`** (quyền `driver.self`):

1. Thân `{deviceId, events[≤ 50]}`; mỗi sự kiện có các trường như của `events:batch` cộng `reasonCode` (vì sao không xử lý được). Chỉ `eventId` là bắt buộc. Giá trị không đọc được thì để trống, loại lạ giữ dạng chữ, trường lạ bị bỏ. Mã không phải UUID được đổi thành một UUID ổn định theo công ty và chuỗi đó.
2. Trả `200 {accepted}`: những mã máy chủ đã giữ, đúng như điện thoại gửi. Điện thoại chỉ được xoá những mã này. Gửi lại, hoặc sự kiện đã có trong `driver_events`: vẫn xác nhận, không sinh thêm gì, nên không cần `Idempotency-Key`. Gửi lại với `payload` khác (tài xế vừa chụp lại ảnh): nếu dòng còn `OPEN` và do chính người đó báo thì thay `payload`, `reason_code`, `app_version` và tăng `version`, không mở việc thứ hai (EP-004-R02). Lỗi tạm thời: `503`. Lỗi khác của một sự kiện: chỉ thiếu mã đó.
3. Đây là ngoại lệ thứ hai của Đ-03: không trả `426`, vì sự kiện của ứng dụng cũ cũng phải tới được văn phòng.
4. Không lưu toạ độ, có đồng ý hay không (BR-28): `location` và mọi khoá toạ độ trong `payload` bị bỏ. `payload` quá 64 KB được thay bằng `{"payloadTooLarge": true}`. Ký tự U+0000 bị bỏ.
5. Giới hạn 10 lần/phút/thiết bị như `client-logs`, bộ đếm riêng. Số đo `tms.driver_events.undelivered{reason}`, tối đa 60 mã lý do khác nhau mỗi máy chủ, sau đó gộp vào `OTHER`. Log không có nội dung sự kiện.
6. `reported_by` là người đang đăng nhập; `driver_user_id` là chính người đó, để trống với lý do `OWNER_UNKNOWN`.

**Việc cần xử lý:** `UndeliveredEventReceived` tạo một việc `DATA_ANOMALY` có `source_ref_type = 'UndeliveredEvent'`, `source_ref_id` là mã sự kiện. `POST /work-items/{id}/close` trả `INVALID_STATE_TRANSITION` với việc này; nó chỉ đóng theo `UndeliveredEventResolved`. Nếu sau đó `events:batch` hoặc nhập bù ghi được chính sự kiện đó, cùng giao dịch chuyển dòng sang `ENTERED` và phát `UndeliveredEventResolved`.

**Màn hình văn phòng** (quyền `trip.backfill`): `GET /undelivered-events/{id}` và `POST /undelivered-events/{id}/resolve`.

- "Nhập bù" chỉ có với các loại sự kiện của nhập bù (BR-18), chuyến có thật và điểm, việc còn trong chuyến. Cách này gửi lại đúng mã sự kiện của điện thoại, nên bản trên máy tài xế gửi sau sẽ là `DUPLICATE` (BR-15). Giờ bấm giữ nguyên tới giây nếu người nhập không sửa.
- Mọi trường hợp khác chỉ có "Bỏ qua" kèm ghi chú bắt buộc.
- Ảnh của tài xế đã lên kho ảnh dùng được làm ảnh chứng từ (JPEG, không dùng chữ ký). Ảnh chưa lên thì màn hình nêu tên. Kho ảnh đang lỗi thì ảnh mang `checked = false`; vẫn xem, nhập bù và bỏ qua được (EP-004-R03).

**Chủ dự án chốt ngày 2026-12-23:**

- `SOS_RAISED` bị từ chối mà được bàn giao vẫn là việc `SOS` mức `CRITICAL`, báo cùng những người như SOS thường (Đ-19) và leo thang như thường, kể cả khi đã bấm từ nhiều giờ trước. Tiêu đề ghi giờ bấm.
- `LOCATION_SAMPLES` bị từ chối: máy chủ xác nhận và đếm, không lưu, không báo ai.
- Văn phòng đã bỏ qua một sự kiện mà điện thoại báo lại với nội dung mới (tài xế chụp lại ảnh rồi vẫn bị từ chối): máy chủ xác nhận, không đổi dòng và không mở lại việc. Chấp nhận rủi ro này vì hiếm gặp (EP-004-R04).

```sql
create table execution.undelivered_events (
  id uuid primary key,
  company_id uuid not null,
  created_at timestamptz not null default now(),
  created_by uuid,
  updated_at timestamptz not null default now(),
  updated_by uuid,
  version bigint not null default 0,
  driver_user_id uuid,
  reported_by uuid not null,
  device_id uuid not null,
  type text,
  trip_id uuid,
  stop_id uuid,
  stop_task_id uuid,
  payload jsonb not null default '{}',
  device_time timestamptz,
  app_version text,
  reason_code text not null,
  received_at timestamptz not null,
  resolution text not null default 'OPEN' check (resolution in ('OPEN', 'ENTERED', 'DISMISSED')),
  resolved_by uuid,
  resolved_at timestamptz,
  resolution_note text
);

create index ix_undelivered_events_resolution
  on execution.undelivered_events (company_id, resolution, received_at);
```

## Đ-63. Hàng chưa sẵn sàng, điểm lấy hẹn lại, huỷ muộn (2026-12-23)

**Vênh:** `NOT_READY` ghi việc lấy `DONE_WITH_ISSUES`, nên đơn được coi là đã lấy hàng và tài xế vẫn phải đi giao. Đơn huỷ muộn sau khi giao một phần, sau khi chuyển chuyến hoặc khi chuyến đã kết thúc không để lại việc nào cho hàng còn trên xe (ENG-203, ENG-204, ENG-205; EP-005).

**Chốt, hiện thực DEC-08 của Đ-60 (khách chưa xác nhận) và các quyết định của chủ dự án ngày 2026-12-23:**

1. `NOT_READY` đóng việc lấy là `FAILED`, `failure_party = CUSTOMER`. Chỉ cần ảnh.
2. Đơn chưa lấy được hàng ở điểm nào và không còn điểm lấy chưa xong trên chuyến: việc giao của đơn rời chuyến. Còn điểm lấy chưa xong thì xét lại khi điểm đó kết thúc. Đã lấy được hàng ở điểm khác thì việc giao ở lại chuyến.
3. Khi chưa hẹn lại, đơn là `PICKING_UP` và không vào danh sách chờ, vì chưa có gì để chở. Hẹn lại điểm lấy xong thì đơn là `UNASSIGNED` và xếp chuyến được.
4. Chỉ hẹn lại được điểm lấy khi đơn còn việc giao chưa kết thúc.
5. Chuyến đi không vẫn nằm trong dữ kiện của dòng bảng kê (điểm lấy `FAILED`). Nó không tính là lượt giao lại, và không làm mốc "đã lấy hàng" khi xếp kỳ.
6. Việc giao cuối kết thúc mà điểm lấy hẹn lại chưa xong: chưa chuyến nào chạy tới thì huỷ điểm; đang chạy hoặc đã lấy ở chuyến khác thì giữ nguyên. Cả hai trường hợp mở một việc cần xử lý, nói hàng đã lên xe hay chưa và khuyên tạo đơn mới. Việc giao cuối thất bại cũng là kết thúc: việc cần xử lý khi đó nói rõ là giao thất bại, và khuyên hẹn giao lại cho phần hàng đã lên xe. Mỗi điểm lấy chỉ có một việc cần xử lý, kể cả khi đơn được giao lại rồi kết thúc lần nữa. Đơn kết thúc là `DONE_WITH_ISSUES`. `order` quyết định dưới khoá của mình rồi phát `RearrangedPickupStranded`.
7. Huỷ muộn còn hàng thì mỗi xe còn hàng của đơn có đúng một việc cần xử lý (chủ dự án, 2026-12-24). Hàng đi cùng việc giao được tính là một nơi: việc cần xử lý ở chuyến còn mở đang mang việc giao, không có thì ở chuyến đã lấy hàng, kể cả khi chuyến đó đã kết thúc hoặc bị huỷ. Điểm lấy hẹn lại đã lên xe khác, và chuyến đó không mang việc giao nào của đơn sau lúc lấy, thì chuyến đó là một nơi riêng; việc giao bị bỏ khỏi chuyến trước khi lấy hàng không tính. Khi có nhiều nơi, tiêu đề việc ghi mã chuyến. Hàng được chuyển tay giữa hai xe thì hệ thống không biết và có thể kể dư một nơi. Chỉ khi mọi điểm giao đã xong hoặc đã có đơn trả riêng mới coi là hết hàng; đơn trả của một điểm giao không che phần hàng của điểm khác, còn đơn trả của lần huỷ muộn thì bao cả đơn (chủ dự án, 2026-12-23). Cảnh báo khi huỷ chuyến theo cùng quy tắc, và tính cả hàng đã lấy ở chuyến khác không còn chạy, kể cả khi chuyến này còn điểm lấy của đơn. Đã có đơn trả cho cả đơn thì việc cần xử lý của từng điểm giao không tạo thêm đơn trả; điều phối đóng việc đó bằng ghi chú. Đơn trả tạo bằng tay thì theo mục 8.
8. Số lượng còn trên xe là không biết khi đã giao một phần (kể cả ở lượt giao trước, rồi giao lại thất bại), khi một phần đã có đơn trả riêng, khi hàng của đơn ở nhiều xe, hoặc khi đơn nhiều điểm lấy còn điểm chưa lấy được hàng (dòng hàng không gắn theo điểm lấy; Đ-41 mục 6 và 13). Đơn chỉ có một điểm lấy mà giao thất bại thì vẫn coi là cả đơn còn trên xe, dù tài xế chưa bấm hoàn thành lấy hàng: xe đã tới điểm giao nên nhiều khả năng tài xế quên bấm (chủ dự án, 2026-12-24). Quy tắc này áp dụng cho cả huỷ muộn và giao thất bại; phần thiếu tài xế đã ghi ở ngoại lệ thì vẫn biết. Riêng khi đơn gốc đã có đơn trả tạo bằng tay còn hiệu lực (chưa huỷ, không sinh từ việc cần xử lý nào) thì mọi số lượng đều là không biết, kể cả phần thiếu đã ghi: đơn trả đó không ghi nó trả phần nào, gắn thêm vào chuyến có thể trả trùng hàng. Khi không biết thì không gắn đơn trả vào chuyến được, điều phối chọn `MANUAL` rồi tạo đơn trả. Đơn trả tạo bằng tay khi đó cũng để trống bốn tổng (khối lượng, thể tích, số kiện, số pallet) cho điều phối nhập. `order` tự xét. Mọi đơn chỉ được chép tổng khi đơn trả gồm mọi điểm giao, chưa lượt giao nào giao được hàng, và đơn gốc chưa có đơn trả nào khác còn hiệu lực. Đơn nhiều điểm lấy còn cần mọi điểm lấy đã xong trên cùng một chuyến và mọi điểm giao còn ở lượt đầu. Đơn trả sau có thể lặp lại nơi lấy hàng của điểm giao đã có đơn trả trước đó; điều phối tự bỏ điểm đó khi đơn trả chưa xếp chuyến (chủ dự án, 2026-12-24). Việc cần xử lý của một điểm lấy hẹn lại (mục 6) chỉ nói về phần hàng của điểm đó, nên cũng luôn như vậy.
9. Gắn đơn trả sau khi chuyển chuyến: việc lấy ghi ở điểm và chuyến đã lấy hàng, việc giao trả ở chuyến đang chạy, nên km có hàng của chuyến sau tính từ lúc xuất phát.

## Đ-64. Gửi chuyến hỏi lại cảnh báo mới (2026-12-24)

**Vênh:** Đ-38 mục 4 chỉ cho `POST /trips/{id}/dispatch` kiểm lại BR-07, BR-08. Cảnh báo BR-09 xuất hiện sau lúc gán, như ngày nghỉ mới của tài xế, không ai thấy (ENG-301; EP-006).

**Chủ dự án chốt (2026-12-24):**

1. Gửi chuyến cũng xét BR-09. Có mã chưa ai xác nhận thì `409 WARNINGS_NOT_ACKNOWLEDGED`, không ghi gì; điều phối xác nhận rồi gửi lại kèm `acknowledgedWarnings`. Không chặn. Chuyến không có cảnh báo mới thì gửi như trước.
2. Mã đã xác nhận lưu ở dòng `DISPATCHED` của `trip_assignments`. Mã được coi là đã xác nhận khi nằm ở lần gán gần nhất hoặc ở một lần gửi sau đó; thu hồi hay sửa chuyến thì không hỏi lại, gán lại thì hỏi lại từ đầu.
3. Xác nhận theo mã, không theo từng xe, tài xế hay chuyến bị trùng (như Đ-27). Chuyến thuê ngoài không xét.

## Đ-65. Chuyển chuyến khi đơn vừa huỷ (2026-12-24)

**Vênh:** đơn bị huỷ đúng lúc chuyến của nó đang được chuyển thì việc của đơn nằm lại trên chuyến mới (EP-006-R01).

**Chủ dự án chốt (2026-12-24):**

1. `POST /trips/{id}/transfer` khoá các đơn của việc được chuyển rồi xét lại. Có đơn đã huỷ thì `409 INVALID_STATE_TRANSITION`, mỗi đơn một dòng `ORDER_CANCELLED` có mã đơn, không ghi gì. Giống `/dispatch`.
2. Việc nền gỡ đơn đã huỷ khỏi chuyến cũ và mở việc cần xử lý nếu còn hàng trên xe (Đ-63 mục 7); sau đó điều phối tải lại chuyến và chuyển tiếp được.
3. Đơn huỷ sau khi việc chuyển đã bắt đầu thì chờ chuyển xong, rồi được gỡ khỏi chuyến mới.

## Đ-66. SOS ngoài ca: báo động đủ dùng và lời báo thật (2026-12-24)

**Vênh:** DEC-03 cho nhận SOS ngoài ca, nhưng ngoài ca thường không có chuyến để lần ra tài xế, và ứng dụng luôn báo "đang gửi" dù máy chủ trả lời gì (ENG-013, ENG-014; EP-007).

**Chốt:**

1. Kết quả của SOS ngoài ca là `APPLIED_WITH_FLAGS` với cờ `outside_shift`. Tiêu đề việc ghi giờ bấm và câu "hệ thống không có ca đang mở"; không nói tài xế đã hết ca, vì `TRIP_STARTED` có thể còn nằm trên máy.
2. `SosRaised` bỏ qua trường lạ khi đọc từ outbox, dù cấu hình JSON chung từ chối trường lạ: một báo động không được kẹt lại vì lệch phiên bản.
3. Ứng dụng chỉ báo "đã tới văn phòng" khi máy chủ nhận SOS, hoặc văn phòng xác nhận qua `events/undeliverable` (chủ dự án, 2026-12-24): văn phòng khi đó có cùng một việc `CRITICAL`. Nút gọi luôn đi kèm. Bị từ chối mà chưa được xác nhận, một lần gửi không thành, mất mạng hoặc quá 30 giây thì báo "chưa gửi được, hãy gọi". Các trạng thái và câu chữ ở tab 5.
4. Việc `SOS`, `INCIDENT` và việc của thao tác chưa gửi được lưu mã tài khoản tài xế (`work_items.driver_user_id`). `GET /work-items` đọc tên và số điện thoại lúc xem, qua `FleetApi.findDriverContact`. Hai trường này không nằm trong tiêu đề, thông báo, nhật ký hay log: nhận và đóng việc ghi cả bản ghi vào `audit_log`, nơi không xoá được, nên ở đó chúng luôn trống.
5. Quay lui về phiên bản trước Đ-66: phiên bản đó từ chối trường lạ, nên `SosRaised` đang chờ trong outbox lúc quay lui sẽ kẹt tới khi triển khai lại. Sau khi quay lui phải xem `event_publication` còn `SosRaised` chưa xong không và báo điều phối.

## Đ-67. Buộc đổi mật khẩu ở máy chủ (2026-12-24)

**Vênh:** tab 7 đòi đổi mật khẩu do quản trị đặt ở lần đăng nhập đầu, nhưng cờ `must_change_password` chỉ là gợi ý cho giao diện: máy chủ vẫn mở toàn bộ API, còn ứng dụng tài xế không có màn hình đổi (ENG-201, ENG-501, ENG-502; EP-008).

**Chốt:**

1. Máy chủ chặn bằng `403 PASSWORD_CHANGE_REQUIRED` ở một chỗ, cạnh bước kiểm phiên. Danh sách đường được phép ở tab 7. Trang công khai `/p/**`, `/t/**` không bị chặn, dù trình duyệt còn cookie của phiên đó.
2. Sự kiện, bàn giao và ảnh của tài xế vẫn được nhận khi chưa đổi mật khẩu: mất việc đã làm hoặc SOS nặng hơn rủi ro của mật khẩu tạm.
3. Đổi mật khẩu thu hồi mọi phiên khác và giữ phiên đang dùng. Mật khẩu mới phải khác mật khẩu hiện tại, nếu không mật khẩu tạm sẽ ở lại.
4. `POST /auth/login` không xét cookie của phiên cũ. Trước đây máy còn giữ cookie của phiên đã thu hồi nhận `401 SESSION_REVOKED` ngay ở bước đăng nhập và không vào lại được.
5. Mọi lần đăng nhập bị từ chối đều tính băm đúng một lần. Vẫn còn chênh lệch nhỏ: chỉ sai mật khẩu của tài khoản đang dùng mới ghi bộ đếm.
6. **Phát hành:** bản ứng dụng tài xế cũ không hiểu mã mới và coi `403` lúc mở là hết phiên, nên không đổi được mật khẩu. Phải phát hành phần máy chủ cùng hoặc sau ứng dụng có màn hình đổi mật khẩu, trước khi chạy thử với tài xế. Nâng `driver.min_app_version` không thay được điều này.

## Đ-68. Thay đổi đến sau khi chốt kỳ (2026-12-25)

**Vênh:** Đ-43 mục 4 cho sự kiện đến muộn chỉ để lại một dòng log. Lần giao lại xong sau khi chốt vì thế mất khỏi bảng kê mà không ai biết (ENG-401, ENG-402; EP-013).

**Chốt:**

1. Dòng của kỳ đã chốt vẫn không bị sửa. `settlement` dựng dòng mới trong bộ nhớ, so với dòng đã chốt; có khác thì ghi vào `settlement.period_discrepancies`.
2. Mỗi đơn trong một kỳ có nhiều nhất một sai lệch đang mở, vì một thay đổi tới bằng nhiều sự kiện. Sự kiện sau cập nhật chính dòng đó; hết khác biệt thì dòng thành `RESOLVED`.
3. **Chứng từ gốc về sau khi chốt không phải sai lệch** (chủ dự án, 2026-12-25). Trạng thái mới vẫn được giữ và vào dòng khi kỳ mở lại. Địa điểm hay loại xe đổi tên trong danh mục cũng không phải sai lệch.
4. Tên người nhận là dữ liệu cá nhân: chỉ ghi là có đổi, không ghi giá trị. Để hai lần đổi khác nhau vẫn phân biệt được, dòng sai lệch giữ thêm `line_checksum`, băm của dòng dựng lại, không tính chứng từ gốc và các tên ở mục 3; so trùng (mục 2 và 6) theo giá trị này.
5. Kế toán xử lý bằng một trong hai cách: đề nghị mở lại kỳ (duyệt xong thì dòng được dựng lại, sai lệch thành `RESOLVED`), hoặc bỏ qua kèm ghi chú (`statement.manage`, có nhật ký). Bỏ qua không xoá thay đổi: lần mở lại sau vẫn đưa nó vào bảng kê.
6. Đã bỏ qua thì cùng khác biệt đó không mở lại, trừ khi kỳ được chốt lần nữa (`period_version`).
7. Web văn phòng chưa có màn hình thông báo, nên màn "Đối soát" hiện số sai lệch đang mở và tải lại mỗi 30 giây.

## Đ-69. Ngưỡng duyệt sửa số liệu tính cộng dồn (2026-12-25)

**Vênh:** ngưỡng của BR-22 tính trên từng lần sửa, nên nhiều lần sửa nhỏ đi qua mà không ai duyệt. Sửa giờ làm đơn sang ngày nghiệp vụ khác, tức có thể sang kỳ khác, cũng không cần duyệt. Chuyến thuê ngoài không có giờ dự kiến thì không tìm ra để sửa (ENG-409, ENG-410, ENG-411; EP-015). Kế toán chưa xác nhận quy tắc này (Đ-60).

**Chốt:**

1. Giá trị gốc của km là số km đã chạy, của thời gian chờ là số phút chờ, trước mọi lần sửa chưa qua duyệt. Lần được duyệt gần nhất đặt lại giá trị gốc. So ngưỡng bằng chênh giữa giá trị mới và giá trị gốc.
2. Hai trường của cùng một đại lượng (km đầu và km cuối; giờ đến và giờ bắt đầu làm hàng) dùng chung giá trị gốc.
3. Sửa giờ đến hoặc giờ xong làm đổi ngày nghiệp vụ [business_day.cutoff_time] thì luôn chờ duyệt, dù lệch ít phút. Giờ cũ trống cũng chờ duyệt.
4. Người duyệt thấy giá trị gốc và chênh cộng dồn. Hai số này tính lại lúc xem, không lưu.
5. Danh sách chuyến lọc ngày theo giờ dự kiến, thiếu thì theo giờ chạy, thiếu nữa thì theo giờ lập, và tìm được theo mã.

## Đ-70. Bảng kê không để người đọc đoán (2026-12-25)

**Vênh:** cột "Tổng km" lặp km của cả chuyến ở từng đơn; điểm không ai ghi người bốc xếp hiện là "Kho"; đổi tham số thì mọi kỳ đang mở đổi theo mà không có lời nào báo (ENG-412, ENG-116, ENG-413; EP-015).

**Chốt:**

1. Cột đổi tên thành "Km chuyến (chung)", cạnh cột "Số đơn trên chuyến" (số đơn có dữ kiện của chuyến đó). Không có dòng tổng nào cộng km qua các đơn. Kỳ chốt trước đó không có số đơn: ô để trống, và so phiên bản hay sai lệch (Đ-68) không coi đó là thay đổi.
2. Không ghi được người bốc xếp thì không có dữ kiện `HANDLED_BY`. Điểm có hàng được bốc dỡ thì dữ kiện thời gian bốc dỡ mang cờ `handled_by_missing`; bảng kê ghi "Không ghi nhận". Điểm chỉ giao thất bại hoặc bỏ qua không có cờ. Thay ý cuối Đ-48 mục 3.
3. Dữ kiện đã ghi giữ nguyên; chuyến được tính lại sau khi sửa số liệu thì theo quy tắc mới.
4. `GET /settings` trả `affectsBilling` cho các khoá mà kỳ đang mở phụ thuộc: `business_day.cutoff_time`, `settlement.default_period_type`, `settlement.default_assignment_rule`, `edit.approval_threshold_pct`, `odometer.deviation_pct`. Trang tham số hỏi lại trước khi đổi. Tham số vẫn chưa có ngày hiệu lực.

## Đ-71. Việc còn dở trước khi chốt kỳ (2026-12-26)

**Vênh:** chốt kỳ chỉ xét phiên bản và trạng thái, nên kỳ còn lần sửa chờ duyệt, chuyến chưa xong hay chứng từ chưa về vẫn chốt mà không ai hay. Lần sửa còn treo lúc chốt thì sau đó không duyệt được, cũng không từ chối được (ENG-403 đến ENG-407; EP-014). Kế toán chưa xác nhận quy tắc này (Đ-60).

**Chốt:**

1. Một loại chặn chốt kỳ, không xác nhận để bỏ qua được: `EVENTS_UNPROCESSED`, sự kiện của `settlement` đã lỗi hoặc chờ quá 30 giây. `event_publication` không có công ty nên số này là của cả hệ thống. Sự kiện hết lượt phát lại thì xử lý theo `/system/failed-events` (tab 4).
2. Các loại phải xác nhận: `PERIOD_NOT_ENDED` (kỳ chưa hết ngày nghiệp vụ cuối), `CORRECTION_PENDING`, `DISCREPANCY_OPEN`, `TRIP_NOT_COMPLETED`, `ORDER_NOT_FINAL` (đơn đang giao lại), `TRIP_DATA_ANOMALY`, `PAPERWORK_MISSING` (chứng từ gốc chưa về văn phòng), `HANDLED_BY_MISSING`. Mỗi loại nêu số đơn và tối đa 20 đơn để mở; riêng sự kiện nêu số lượng, kỳ chưa hết nêu ngày (chủ dự án, 2026-12-25).
3. Việc còn dở được tính lại trong giao dịch chốt kỳ. Loại nào chưa được xác nhận thì `409`, kể cả loại vừa xuất hiện sau khi Kế toán xem báo cáo. Xác nhận theo loại, không theo từng đơn. Loại và số lượng đã xác nhận ghi vào nhật ký `PERIOD_WARNINGS_ACKNOWLEDGED`.
4. Kỳ đã chốt: duyệt lần sửa vẫn bị chặn (`PERIOD_CLOSED`), từ chối thì được, vì từ chối không đổi số liệu nào.
5. `settlement` không đọc `dispatch`, `order` hay `execution`: trạng thái lần sửa, trạng thái đơn và mã bất thường tới bằng sự kiện. Đơn và chuyến có trước bản này không có dữ liệu đó nên không sinh cảnh báo.
6. **Phát hành:** máy chủ và web văn phòng triển khai cùng lúc. Web bản cũ không xác nhận được cảnh báo nên không chốt được kỳ còn việc dở.

## Đ-72. Siết đăng nhập, mã phiên, khoá chống gửi trùng và cỡ yêu cầu (2026-12-26)

**Vênh:** ai biết số điện thoại cũng khoá được tài xế bằng vài lần gõ sai. `user_sessions` và API danh sách phiên giữ mã phiên dùng được. Máy chủ dừng giữa chừng thì khoá chống gửi trùng bị giữ 24 giờ. Proxy không giới hạn thân yêu cầu (ENG-503, 509, 510, 511; EP-027).

**Chốt (ngưỡng ở mục 1 và rủi ro ở mục 3: chủ dự án, 2026-12-25):**

1. **Đăng nhập.** Đếm lần sai trong `shared.rate_limit_buckets`: 5 lần/15 phút cho mỗi cặp tài khoản và địa chỉ thì chặn cặp đó; 50 lần/15 phút cho mỗi tài khoản thì khoá tài khoản 15 phút, ghi nhật ký và báo quản trị. Trả lời khi bị chặn giống hệt khi sai mật khẩu. Đăng nhập đúng xoá bộ đếm của cặp; đặt mật khẩu mới thì mọi địa chỉ được đếm lại từ đầu. Ngưỡng là cấu hình môi trường: `TMS_SECURITY_MAX_FAILED_LOGINS`, `TMS_SECURITY_MAX_FAILED_LOGINS_PER_ACCOUNT`, `TMS_SECURITY_LOCK_DURATION`. `users.failed_login_count` chỉ còn để tham khảo.
2. **Mã phiên.** `identity.user_sessions` khoá theo SHA-256 của mã phiên. Migration băm các dòng đang có trong một bước vì chưa có bản production. Nhật ký cũ không sửa được; mã trong đó đã bị thu hồi. **Còn lại:** `shared.spring_session` là bảng của thư viện và vẫn giữ mã thật, nên bản sao lưu chỉ được bảo vệ bằng mã hoá.
3. **Khoá chống gửi trùng.** Khoá chưa có phản hồi quá 5 phút thì yêu cầu gửi lại cùng thân được lấy lại khoá, đúng một lần. Yêu cầu đầu nếu chỉ chạy chậm thì không ghi đè được phản hồi. **Rủi ro chấp nhận:** yêu cầu đầu đã ghi xong rồi máy chủ mới dừng thì lần gửi lại có thể tạo thêm một bản ghi.
4. **Cỡ yêu cầu.** Caddy trả `413` cho thân quá 2 MB ở `/api/*`. Ứng dụng tài xế coi `413` là bị từ chối và chia nhỏ lô. Thân gửi theo từng khúc, không khai độ dài, có thể tới ứng dụng một phần rồi bị cắt ở 2 MB.

## Đ-73. Giờ kết thúc ca, chạy khi chưa nhận chuyến, mục tiêu chỉ số vào cài đặt (2026-12-26)

**Vênh:** ca kết thúc ở giờ máy chủ nhận sự kiện, hoặc ở lúc việc nền chạy, nên giờ ca dài hơn thực tế. Sơ đồ chuyến không có mũi tên cho trường hợp tài xế chạy mà chưa bấm nhận, dù mã vẫn cho phép. Mục tiêu của bốn chỉ số nằm cứng trong mã (ENG-113, ENG-115, ENG-311; EP-026).

**Chốt:**

1. Thao tác cuối của ca ghi theo giờ điện thoại, không sau giờ máy chủ và không trước lúc mở ca. Tài xế tự đóng: ca kết thúc lúc bấm, không trước thao tác cuối. Ca tự đóng: kết thúc ở thao tác cuối (DEC-19); lúc đóng thật nằm ở `updated_at` và nhật ký `SHIFT_AUTO_CLOSED`.
2. Ca đã đóng trước bản này giữ nguyên giờ cũ.
3. `DISPATCHED → IN_PROGRESS` là một mũi tên của sơ đồ, chỉ cho chuyến xe công ty; sự kiện vẫn gắn cờ `out_of_order`. Mọi lần đổi trạng thái chuyến đi qua `Trip.apply`.
4. Bốn khoá `kpi.target_*` giữ mục tiêu, mặc định bằng giá trị cũ. Mốc 750 kg của rơ-moóc chờ DEC-16.

## Đ-74. Cảnh báo cho điều phối (2026-12-26)

**Vênh:** điều phối chỉ được báo khi chuyến chưa mở xem. Không ai báo khi chuyến đã xem mà chưa nhận, đã nhận mà chưa chạy, sắp trễ khung giờ, hoặc khi tài xế bị ngưng giữa chuyến. Bản ghi lệch giữa các phân hệ chỉ là một con số trong số đo (ENG-112, 302, 303, 304; DEC-09, DEC-10; EP-018).

**Chốt:**

1. **Chuyến.** Việc nền mỗi phút mở `TRIP_NOT_ACCEPTED`, `TRIP_NOT_STARTED` và `STOP_LATE`, mức `HIGH`, một việc cho mỗi lần gửi. Đóng tay thì không mở lại cho tới lần gửi sau. Hết lý do thì việc tự đóng, chậm nhất một phút sau.
2. **Không báo hai lần.** Chuyến gửi sát giờ được chừa thêm `dispatch.unseen_alert_min` phút sau lúc gửi. Chuyến đang có `TRIP_UNSEEN` chưa đóng thì không có `TRIP_NOT_ACCEPTED`. Hai quy tắc này và ba mức 60, 15, 30 phút chờ điều phối xác nhận (DEC-10).
3. **Trễ khung giờ.** Đọc khung giờ hiện tại từ `order`; nhiều đơn ở một điểm thì lấy giờ kết thúc sớm nhất. Không dự báo đường đi. Chuyến thuê ngoài không xét. `dispatch.late_alert_min = 0` là tắt.
4. **Tài xế bị ngưng.** Tạm ngưng, lưu trữ hồ sơ hoặc khoá tài khoản vẫn lưu được ngay; mỗi chuyến chưa `COMPLETED`, chưa `CANCELLED` của tài xế có một việc `DRIVER_UNAVAILABLE`. Cho làm lại không đóng việc.
5. **Dữ liệu lệch.** Mỗi kiểm tra và mỗi bản ghi có một việc `DATA_ANOMALY` đang mở, `source_ref_type = 'Consistency.<kiểm tra>'`. Đóng mà chưa sửa thì đêm sau mở lại.

## Đ-75. Ghim bản đồ cho địa chỉ nhập tay (2026-12-26)

**Vênh:** địa chỉ không có trong danh mục không có toạ độ, nên tài xế không bấm chỉ đường được và BR-10 không kiểm được lúc đến (ENG-209, EP-021).

**Chốt (làm trước khi có khoá Vietmap và bản đồ nền: chủ dự án, 2026-12-26):**

1. Điểm không chọn địa điểm trong danh mục có nút đặt ghim: tìm qua `/geocode`, kéo ghim, bấm bản đồ hoặc nhập toạ độ. Lưu vào `lat`, `lng` của điểm; API và bảng không đổi. Địa điểm trong danh mục dùng toạ độ của danh mục.
2. Ghim không bắt buộc. Vị trí mặc định của bản đồ không bao giờ được lưu nếu điều phối chưa chọn.
3. Sửa địa chỉ sau khi đặt ghim thì màn hình nhắc kiểm tra lại, không tự bỏ ghim.
4. Bản đồ hoặc dịch vụ tìm hỏng thì vẫn nhập toạ độ và lưu đơn được.
5. **Còn lại (DEC-21):** thử với khoá Vietmap và bản đồ nền thật; xem điều khoản có cho lưu lâu dài toạ độ chọn thẳng từ kết quả tìm mà không kéo ghim hay không.

## Đ-76. Sửa lỗi sau đợt kiểm thử toàn hệ thống (2026-12-26)

**Vênh:** đợt kiểm thử ngày 2026-12-26 (`reports/qa/`) ghi 16 lỗi. Các ý dưới đây là phần làm đổi hoặc làm rõ quy tắc; lỗi còn lại chỉ là sửa giao diện cho đúng đặc tả.

**Chốt:**

1. **Thao tác tài xế (BUG-005).** Ứng dụng lưu thao tác ngay khi bấm, không chờ GPS. Toạ độ gắn vào sau, chờ tối đa 12 giây; trong lúc đó sự kiện và các sự kiện sau nó chưa gửi, để giữ thứ tự. Hết hạn thì gửi không có toạ độ. Trước đây đóng ứng dụng trong 10 giây chờ GPS thì mất thao tác.
2. **Quyền trước, dữ liệu sau (BUG-008).** Mỗi endpoint hỏi quyền của use case đã khai trước khi đọc tham số và thân yêu cầu. Use case vẫn tự kiểm như cũ (ADR-23).
3. **Dữ liệu bị từ chối với `422 VALIDATION_FAILED`:**
   - điểm của đơn hoặc của mẫu đơn định kỳ có vĩ độ ngoài -90..90 hoặc kinh độ ngoài -180..180 (`INVALID_LAT`, `INVALID_LNG`, BUG-002). Toạ độ trong sự kiện của tài xế không bị từ chối theo cách này, để không mất sự kiện;
   - email liên hệ của khách hàng sai dạng (`INVALID_EMAIL`, BUG-009); để trống thì được;
   - hạng GPLX không thuộc chế độ phân hạng đã chọn (`INVALID_LICENSE_CLASS`, BUG-010). Danh sách là mọi hạng theo Điều 57 Luật 36/2024/QH15 và Điều 16 Thông tư 12/2017/TT-BGTVT, không chỉ hạng lái xe tải;
   - mẫu bảng kê của hợp đồng khác `STANDARD`, `BY_STOP` (`INVALID_STATEMENT_TEMPLATE`, BUG-011).
   Bản ghi cũ đã lưu giá trị sai vẫn đọc được; lần sửa sau phải chọn lại giá trị đúng.
4. **Trường bắt buộc kiểu nguyên thuỷ (BUG-007).** Thiếu `archived`, `sortOrder`, `version`… vẫn là `400 MALFORMED_REQUEST`, nay có tên trường trong `errors`. Không đặt giá trị mặc định: thiếu `archived` mà hiểu là `false` sẽ lặng lẽ khôi phục bản ghi đã lưu trữ. `openapi.yaml` ghi điều này ở mô tả của trường. **Còn lại:** đưa các trường này vào `required` là đúng nhất nhưng `oasdiff` coi là phá vỡ v1, nên cần chủ dự án cho qua trong `api/oasdiff-err-ignore.txt`.
5. **Trang nhập đơn (BUG-006).** `/orders/new`, `/orders/{id}/edit` và `/recurring-orders/new` cần `order.write`; người chỉ có `order.read` mở mẫu định kỳ thì thấy biểu mẫu khoá.
6. **Lưu lúc mất mạng ở Admin.** Thao tác ghi không nhận được trả lời của máy chủ thì báo ngay và nhắc xem lại dữ liệu trước khi thử lại, vì có thể máy chủ đã lưu. Không giữ thao tác để tự gửi khi có mạng lại: khác ứng dụng tài xế, người dùng văn phòng có thể đã sửa việc khác. Đăng xuất không tới được máy chủ thì ở lại trang và báo, vì phiên vẫn còn sống. Máy chủ treo mà mạng không đứt thì cũng báo như vậy khi quá hạn chờ (tab 8 § Thời hạn và số kết nối).

## Đ-77. Sửa 16 lỗi của đợt kiểm thử chức năng lần hai (2026-12-26)

**Vênh:** đợt kiểm thử thứ hai ngày 2026-12-26 (kết luận chưa sẵn sàng phát hành; báo cáo không lưu trong repo) ghi 16 lỗi, đánh số lại từ BUG-001, không trùng với số ở Đ-76. Chủ dự án yêu cầu sửa hết. Các ý dưới đây là phần làm đổi hoặc làm rõ quy tắc; lỗi còn lại chỉ là sửa giao diện hoặc sửa test.

**Chốt:**

1. **Ảnh bằng chứng (BUG-001, BUG-002).** Bấm "Chụp" thì khung hình và giờ chụp được lấy ngay, sau đó mới đợi toạ độ để đóng dấu, tối đa 3 giây. Quá hạn thì ảnh ghi giờ và mã chuyến, không có toạ độ; toạ độ tới sau, trước khi gửi biểu mẫu, vẫn đi kèm sự kiện. Nút "Chụp" chỉ bấm được khi camera đã có hình; chụp hỏng thì báo.
2. **Bảng điều phối (BUG-005, sửa Đ-38).** Khi xem hôm nay, `trips` có thêm mọi chuyến `IN_PROGRESS`, kể cả đã quá giờ dự kiến. Xem ngày khác thì như cũ. Vì thế "Chuyến hôm nay" ở trang chủ cũng tính các chuyến này.
3. **Khách đã lưu trữ (BUG-008).** Không tạo được đơn hay mẫu định kỳ mới, và mẫu cũ không sinh đơn: `CUSTOMER_ARCHIVED`. Đơn đang có vẫn sửa, chạy, tách và trả hàng được.
4. **Hồ sơ tài xế (BUG-007).** Chỉ lập cho tài khoản đang hoạt động có quyền `driver.self`: `NOT_A_DRIVER_ACCOUNT`.
5. **Dữ liệu CSDL không nhận (BUG-003, BUG-013), đều là `422 VALIDATION_FAILED`:**
   - số không vừa cột ở loại xe và đơn hàng: `TOO_LARGE`;
   - `receivingHoursJson` không phải JSON: `INVALID_JSON`; không kiểm nội dung vì chỉ để hiển thị;
   - điểm của đơn chỉ có một trong hai số vĩ độ, kinh độ: `COORDINATE_PAIR_REQUIRED`;
   - giá trị khác mà PostgreSQL từ chối (chữ quá dài, số quá lớn, U+0000, JSON sai): không có `errors`, chỉ có `detail` chung. Vi phạm ràng buộc vẫn là 500, vì đó là lỗi của ứng dụng.
   Riêng sự kiện của tài xế: ký tự U+0000 bị bỏ đi và sự kiện vẫn được ghi, như lúc bàn giao ở Đ-62.
6. **Trường bắt buộc trong openapi (BUG-015, làm nốt ý 4 của Đ-76).** Trường kiểu nguyên thuỷ của thân yêu cầu nằm trong `required`. Máy chủ vốn đã từ chối khi thiếu nên không ứng dụng nào đang chạy được mà hỏng; các dòng `oasdiff` tương ứng nằm trong `api/oasdiff-err-ignore.txt`.
7. **Lỗi thiếu tham số (BUG-014).** Trả `code: MALFORMED_REQUEST` và tên tham số trong `errors`.
8. **Tìm kiếm (BUG-012).** `%`, `_` và `\` người dùng gõ là ký tự thường ở mọi ô tìm kiếm.
9. **Hỏi lại trước khi làm (BUG-010).** Lưu trữ đơn định kỳ, nhận và trả chứng từ gốc, gỡ thiết bị hành trình cần người dùng xác nhận.
