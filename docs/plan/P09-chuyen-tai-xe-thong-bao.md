# P09 · Lõi chuyến (`dispatch`), chuyến của tài xế, thông báo, giấy vận tải trên app

> Đợt 2 · Mốc M3 (cuối tuần 8) · Chức năng: PLT-03, DRV-02 · BR-19, BR-29 (từ chối) · Cần xong trước: P07, P08 · Nhánh gợi ý: `feat/DRV-02-*`, `feat/PLT-03-*`, `chore/P09-dispatch-core`

## Mục tiêu

Tài xế nhận thông báo đẩy khi có chuyến, xem danh sách và chi tiết chuyến (kể cả khi mất sóng), nhận hoặc từ chối chuyến, mở màn hình giấy vận tải. Để có chuyến cho tài xế, phase này dựng **lõi** `dispatch` (xem README § "Một chỗ khác thứ tự với tab 10"); kiểm ràng buộc gán và màn hình lập chuyến ở P10.

## Đọc trước (bắt buộc)

- `docs/02-nghiep-vu.md` § Chuyến (`trips.status`), § Điểm dừng và việc tại điểm, BR-19, BR-29
- `docs/03-co-so-du-lieu.md` § Điều phối (`dispatch`): `trips` (có `driver_user_id`), `stops`, `stop_tasks` (chỉ mục duy nhất có điều kiện, cột yêu cầu bằng chứng)
- `docs/dinh-chinh-dac-ta.md` Đ-05 (`dispatch.trip_assignments`, `identity.push_subscriptions`), Đ-13 (`notification.notifications`), Đ-18 (giấy vận tải), Đ-24 (chép yêu cầu bằng chứng lúc gửi), Đ-27 (`driver_user_id`, `TripCancelled` mang `driverUserId`)
- `docs/04-api-su-kien.md` § Dành cho tài xế, § Sự kiện nghiệp vụ (`TripDispatched`, `TripChanged`, `TripRecalled`, `TripAccepted`, `TripRejected`, `TripCancelled`, `StopTaskChanged`)
- `docs/05-ung-dung-tai-xe.md` § Loại sự kiện (`TRIP_SEEN`, `TRIP_ACCEPTED`, `TRIP_REJECTED`, `CHANGE_ACKNOWLEDGED`), § Thông báo đẩy, § Giấy vận tải
- `docs/06-tich-hop-ben-ngoai.md` § Thông báo đẩy; `docs/adr/ADR-16-thu-vien-web-push.md` (kết quả thử ở P09-T00)
- `docs/bao-cao-cong-nghe.md` § 4.1 (PLT-03), § 4.4 (DSP-01 cột Máy chủ), § 4.5 (DRV-02)

## Task

### P09-T00 · Thử thư viện Web Push (ADR-16)

- Dời từ P01-T08 (chủ dự án chốt 2026-11-29). Theo § Tiêu chí chọn của `docs/adr/ADR-16-thu-vien-web-push.md`: dựng thử từng ứng viên trên Java 25 với VAPID, gửi tới một trình duyệt thật (Chrome và Safari iOS đã cài PWA nếu có máy). Ghi kết quả vào § Kết quả của ADR-16 theo quy trình `docs/adr/README.md` và ghim phiên bản; **chủ dự án duyệt** trước khi đổi trạng thái ADR.
- Mã thử để ở nhánh riêng, không merge vào `backend/`.

### P09-T01 · Lõi `dispatch`: bảng, máy trạng thái chuyến

- Migration `dispatch.trips`, `stops`, `stop_tasks`, `trip_assignments` đúng DDL; chỉ mục theo tab 3 (`trips (driver_id, status)`…).
- Aggregate `Trip` với máy trạng thái 7 trạng thái (chuyển trạng thái là sealed interface; sai → 409 `INVALID_STATE_TRANSITION`), gồm nhánh thuê ngoài `DRAFT → IN_PROGRESS` và `TRANSFERRED` là trạng thái trung gian (Đ-04). Mã `CX-yymm-nnnnn`.
- Use case tối thiểu để có dữ liệu: tạo chuyến từ đơn (qua `OrderApi`, chặn đơn cha đã tách), gán xe/tài xế **chưa kiểm BR-07/08/09** (đánh dấu rõ `// P10 thêm EligibilityPolicy`), gửi (`DISPATCHED`) và thu hồi. Khi gán: chép `driver_user_id` từ `FleetApi` (Đ-27). Khi gửi: chép yêu cầu bằng chứng của khách vào từng `stop_task` qua `MasterdataApi` (Đ-24).
- Phát `StopTaskChanged` khi việc được tạo/bỏ/đổi, `TripDispatched`, `TripChanged`, `TripRecalled` (mang `driverUserId`).
- Kiểm thử jqwik: mọi chuỗi chuyển ngẫu nhiên chỉ đi theo sơ đồ tab 2; một `order_point` chỉ có một `stop_task` còn hiệu lực (ràng buộc DB).

### P09-T02 · `GET /driver/trips?since=` (DRV-02, BR-19)

- Thuộc `execution`, đọc qua `DispatchApi` (execution → dispatch được phép); con trỏ `(updated_at, id)`; trả chuyến từ `DISPATCHED` có `driver_user_id` là người đăng nhập và chuyến hoàn thành trong `driver.history_days` ngày, kèm điểm, việc, hàng, yêu cầu bằng chứng, xe gắn với chuyến.
- `AccessScope` lọc bằng SQL; chuyến không phải của mình → 404.
- Kiểm thử: `BR19_driverSeesOwnDispatchedTrip`, `BR19_otherDriverTripReturns404`, `BR19_completedTripOlderThanHistoryHidden`, `BR19_draftTripHidden`.

### P09-T03 · Sự kiện nhận/từ chối chuyến

- Bộ xử lý `TRIP_SEEN` (ghi `first_seen_at`), `TRIP_ACCEPTED` (`DISPATCHED → ACCEPTED`, phát `TripAccepted`), `TRIP_REJECTED` (bắt buộc `reasonCode` nhóm `REJECT`; chuyến về `DRAFT`, bỏ gán tài xế, phát `TripRejected`), `CHANGE_ACKNOWLEDGED`. Gọi `DispatchApi`; sự kiện ghi `driver_events`.
- Kiểm thử: `BR29_rejectRequiresReason`, `BR29_rejectReturnsTripToDraftAndUnassignsDriver`; sự kiện đến khi chuyến đã đổi trạng thái vẫn được ghi (khung cho BR-16 ở P12).

### P09-T04 · Thông báo (PLT-03)

- `notification.notifications`, `GET /notifications`, `POST /notifications/{id}/read` (`@AuthenticatedOnly`, chỉ của mình).
- `identity.push_subscriptions`, `POST, DELETE /driver/push-subscriptions` (`driver.self`).
- `PushSender` interface + bản giả ghi vào bộ nhớ (kiểm thử) + bản thật theo ADR-16, khoá VAPID từ biến môi trường/SSM; đăng ký trả 404/410 thì xoá.
- Listener idempotent: `TripDispatched`, `TripChanged`, `TripRecalled`, `TripCancelled` (`Urgency: high`) đẩy tới tài xế; `TripRejected` báo điều phối. Nội dung `{type, tripId, title}`, không có dữ liệu cá nhân hay địa chỉ.
- Kiểm thử: sự kiện phát lại không gửi hai lần; nội dung không chứa số điện thoại/địa chỉ.

### P09-T05 · PWA: danh sách, chi tiết, giấy vận tải

- Dexie `trips`, `stops`, `tasks` + `useLiveQuery`; bộ đồng bộ kéo `/driver/trips?since=` thật; thay đổi từ điều phối hiện thông báo, tài xế bấm "Đã xem" (`CHANGE_ACKNOWLEDGED`).
- Nhận/từ chối (lý do chọn từ danh sách); service worker nhận `push`, `notificationclick` mở đúng chuyến; trên iPhone chỉ xin quyền thông báo từ một lần bấm nút.
- Màn hình "Giấy vận tải" chỉ đọc từ `ACCEPTED`, dựng từ dữ liệu trên máy (xem được khi mất sóng), hiện số phiên bản; danh sách trường lấy từ `packages/domain`.

### P09-T06 · Demo M3 và kiểm thử

- Kiểm thử quyền cho mọi endpoint mới; Playwright phần đầu luồng 3: tài xế nhận chuyến, mở giấy vận tải ở chế độ máy bay.
- Cập nhật `ops/seed` sinh chuyến `DISPATCHED` cho tài xế demo.

## Tiêu chí ra phase

- [ ] BR-19, BR-29 (từ chối) có ca đúng và vi phạm.
- [ ] Thông báo đẩy tới được Android và iPhone đã cài PWA khi màn hình khoá.
- [ ] Demo M3 trên `staging`: tạo đơn → tạo chuyến → gửi → tài xế nhận → xem giấy vận tải khi mất sóng.

## Điểm chặn / câu hỏi

- ADR-16 phải được chủ dự án duyệt trước P09-T04 (bản thật của `PushSender`).
- Danh sách trường bắt buộc của giấy vận tải: đối chiếu NĐ 158/2024 (sửa bởi NĐ 218/2026) trước khi phát hành; trong lúc chờ dùng danh sách ở Đ-18 và đánh dấu "chờ đối chiếu".
- (Để lại từ P08) `StopTaskChanged` có thể đến sai thứ tự (listener chạy bất đồng bộ, có phát lại): `order` hiện chỉ chặn trùng `eventId`. Trước khi `dispatch` phát sự kiện, thêm cách bỏ qua sự kiện cũ hơn (cột mới ở `order_points`, cần Đ-xx).
- (Để lại từ P08) Hẹn lại một điểm đang nằm trong chuyến: `dispatch` không nghe `OrderUpdated`, nên việc tại điểm vẫn `PENDING`. Quyết ở P09/P10: chặn, hoặc phát sự kiện để `dispatch` huỷ việc.
