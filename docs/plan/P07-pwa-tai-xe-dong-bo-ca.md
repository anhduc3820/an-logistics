# P07 · Vỏ PWA tài xế, bộ đồng bộ, ca làm việc, lõi `execution`

> Đợt 1 · Chức năng: DRV-01 · BR-15, BR-17, BR-27, BR-28 · Cần xong trước: P04, P06-T01/T02 · Nhánh gợi ý: `feat/DRV-01-*`, `feat/DRV-09-sync-core`

## Mục tiêu

Tài xế cài được ứng dụng vào màn hình chính, đăng nhập, đồng ý chính sách, mở/đóng ca; bộ đồng bộ "ghi trước, gửi sau" và đường nhận sự kiện `events:batch` ở máy chủ chạy được với các loại sự kiện của ca và vị trí. Các phase P09, P11, P13 chỉ thêm loại sự kiện mới vào khung này.

## Đọc trước (bắt buộc)

- `docs/05-ung-dung-tai-xe.md` toàn bộ (đây là tab chính của phase)
- `docs/adr/ADR-05-ung-dung-tai-xe-pwa-offline.md`, `ADR-06-su-kien-tai-xe-chi-ghi-them.md`
- `docs/03-co-so-du-lieu.md` § Thực hiện chuyến (`execution`): `driver_events`, `event_locations`, `shifts`; § Khối lượng, phân vùng và thời hạn lưu; § Quyền cơ sở dữ liệu (hàm `SECURITY DEFINER`)
- `docs/dinh-chinh-dac-ta.md` Đ-02 (chỉ 3 kết quả được lưu), Đ-03 (426 vẫn xử lý lô), Đ-05 (`execution.shift_trips`), Đ-09, Đ-10 (client-logs), Đ-24 (bảng tra cứu đồng ý), Đ-29 (`event_locations`)
- `docs/04-api-su-kien.md` § Dành cho tài xế, § Sự kiện nghiệp vụ (`PhoneLocationsRecorded`, `DataAnomalyDetected`, `ConsentGranted/Withdrawn`)
- `docs/02-nghiep-vu.md` BR-15, BR-17, BR-27, BR-28
- `docs/bao-cao-cong-nghe.md` § 2.4, § 4.5 (DRV-01, DRV-04 cột Máy chủ, DRV-09)

## Task

### P07-T01 · Bảng `execution` và bảng tra cứu đồng ý

- `execution.driver_events` (chỉ `SELECT, INSERT` cho `tms_app`), `execution.event_locations` phân vùng theo tháng + hai hàm `SECURITY DEFINER` (`ensure_event_location_partitions`, `drop_event_location_partition`) + việc nền 02:00 tạo trước 2 tháng, `execution.shifts`, `execution.shift_trips`.
- Bảng tra cứu đồng ý của `execution` cập nhật từ `ConsentGranted`/`ConsentWithdrawn` (listener idempotent).
- Kiểm thử: `UPDATE`/`DELETE` `driver_events` bị DB từ chối; phân vùng tháng sau đã có sẵn.

### P07-T02 · `POST /driver/events:batch` và `DriverEventProcessor`

- Nhận tối đa 50 sự kiện, xử lý theo `deviceTime`, **mỗi sự kiện một giao dịch** (`TransactionTemplate`); `INSERT … ON CONFLICT (id) DO NOTHING` (BR-15).
- Kết quả từng sự kiện: `APPLIED`, `APPLIED_WITH_FLAGS`, `DUPLICATE`, `CONFLICT`, `REJECTED`; chỉ `APPLIED`, `APPLIED_WITH_FLAGS`, `CONFLICT` được lưu vào `driver_events`; `DUPLICATE` và `REJECTED` chỉ có trong phản hồi (Đ-02). Kiểu OpenAPI `DriverEventBatchResult` (5 giá trị) khác `DriverEventStoredResult` (3 giá trị).
- Bộ đếm `tms.driver_events.received{result=…}` (Đ-02) và cảnh báo `REJECTED` > 1% trong 1 giờ trong `infra/terraform/modules/tms-env/alarms.tf` (tab 8); ứng dụng đã đẩy mọi số đo `tms.*` (Đ-33). Thêm bước gửi sự kiện tài xế giả vào `infra/bin/smoke.sh`.
- Đăng ký bộ xử lý theo `type` (mỗi loại một lớp); loại chưa có bộ xử lý → `REJECTED` kèm mã rõ ràng (để các phase sau thêm dần).
- BR-17: lệch giờ quá `sync.clock_skew_min` → cờ `clock_skew` + phát `DataAnomalyDetected`.
- BR-28: bỏ toạ độ khi tài xế ngoài ca hoặc không còn đồng ý; toạ độ hợp lệ ghi vào `event_locations`, không ghi trong `driver_events`.
- Header `X-App-Version` dưới `driver.min_app_version`: endpoint thường → 426; riêng `events:batch` vẫn xử lý cả lô và trả 426 kèm `results[]`, `serverTime` (Đ-03).
- Bộ xử lý cho `SHIFT_ENDED` và `LOCATION_SAMPLES` (chuyển tiếp qua `PhoneLocationsRecorded`, không lưu trong `driver_events`).
- Kiểm thử: `BR15_resendSameEventIdReturnsDuplicate`, `BR15_rejectedEventCanBeResentAfterFix`, `BR17_flagsClockSkew`, `BR17_noFlagWithinThreshold`, `BR28_dropsCoordinatesWithoutConsent`, `BR28_dropsCoordinatesOutsideShift`, `BR28_keepsCoordinatesInShiftWithConsent`; jqwik: lô ngẫu nhiên gửi lặp, đảo thứ tự → cùng tập sự kiện đã lưu, không mất, không trùng.

### P07-T03 · Ca làm việc, bootstrap, log từ ứng dụng

- Aggregate `Shift` (BR-27): mở khi bắt đầu chuyến đầu tiên (bộ xử lý `TRIP_STARTED` ở P11 gọi vào đây), đóng bằng `SHIFT_ENDED` khi không còn chuyến `IN_PROGRESS`, việc nền (ShedLock) tự đóng sau `shift.auto_close_idle_h` giờ không thao tác và không còn chuyến chạy.
- `GET /driver/bootstrap`: ca đang mở, tham số cần cho app, danh mục lý do, trạng thái đồng ý, `sos.hotline`; không có hồ sơ thì app lấy họ tên qua `/me` (Đ-27).
- `POST /driver/client-logs`: ≤ 50 dòng/lần, ≤ 10 lần/phút/thiết bị, chỉ ghi log (che dữ liệu cá nhân), không lưu DB (Đ-10).
- Kiểm thử: `BR27_autoClosesAfterIdle`, `BR27_doesNotCloseWithTripInProgress`; quyền `driver.self` cho cả ba endpoint.

### P07-T04 · Vỏ `apps/driver` (PWA)

- `vite-plugin-pwa` chiến lược `injectManifest`, base `/driver/`, precache giao diện, không cache phản hồi API; `manifest.webmanifest` theo tab 5 § Cài đặt; `registerType: 'prompt'`, chỉ áp dụng bản mới khi hàng chờ trống và không đứng giữa một điểm.
- CSP của Caddy là `script-src 'self'`: đăng ký service worker không được dùng script chèn thẳng trong trang (`injectRegister` không phải `inline`).
- Màn hình hướng dẫn cài (Android, iPhone; nhận biết `standalone`; iPhone chưa cài thì không cho đăng nhập); đăng nhập; `deviceId` UUIDv7 lưu IndexedDB; `navigator.storage.persist()` (bị từ chối thì gửi client-log).
- Màn hình chính sách hiện **trước** khi xin quyền vị trí; nút rút đồng ý.
- Nguyên tắc giao diện tab 5: chữ ≥ 17 px, vùng bấm ≥ 48 × 48, một nút chính lớn cuối màn hình, thanh trạng thái mạng + số thao tác chờ.

### P07-T05 · Dexie và bộ đồng bộ

- Dexie: bảng `trips`, `stops`, `tasks`, `outbox`, `blobs`, `meta`, có số phiên bản và hàm nâng cấp giữ nguyên `outbox`, `blobs`.
- Mỗi thao tác: ghi sự kiện vào `outbox` và cập nhật bản sao trong **cùng một giao dịch Dexie**.
- Bộ đồng bộ: chạy sau thao tác, `visibilitychange`, `online`, mỗi 20 giây khi còn việc; khoá Web Locks; ảnh lên trước (khung, ảnh thật ở P11), sự kiện gửi sau theo lô ≤ 50 đúng `deviceTime`; xử lý từng `result` như bảng tab 5 (`REJECTED` giữ lại, gửi client-log); kéo `/driver/trips?since=` (endpoint ở P09, tạm bỏ qua 404); nhắc khi chờ quá `sync.pending_warn_min`; chặn đăng xuất khi còn việc chờ.
- Kiểm thử Vitest + `fake-indexeddb`: thứ tự gửi, gửi lại sau lỗi mạng, không mất sự kiện khi đóng app giữa chừng, `REJECTED` không bị xoá.

### P07-T06 · Vị trí điện thoại

- Tại mỗi thao tác: `getCurrentPosition` (`enableHighAccuracy`, timeout 10 s, `maximumAge` 30 s), quá hạn thì vẫn ghi sự kiện không toạ độ.
- Trong ca và có đồng ý: `watchPosition`, tối đa 1 điểm/60 giây, gộp thành `LOCATION_SAMPLES`. Ngoài ca hoặc chưa đồng ý thì không gọi API vị trí.

## Tiêu chí ra phase

- [ ] BR-15, BR-17, BR-27, BR-28 có ca đúng và vi phạm; jqwik cho `events:batch` xanh.
- [ ] Trên máy thật (1 Android, 1 iPhone đã cài PWA): cài, đăng nhập, đồng ý, bật chế độ máy bay, thao tác, bật mạng → sự kiện lên máy chủ, không trùng.
- [ ] Tab 5 khớp với mã (nếu đổi trường, sửa tab 5 cùng PR).

## Điểm chặn / câu hỏi

- Kết quả thử thiết bị M2 (danh sách máy hỗ trợ) và quyết định ADR-05 đã chốt; nếu thử thiết bị cho thấy PWA không đạt trên máy tài xế, dừng và báo chủ dự án.
