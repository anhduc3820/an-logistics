# P10 · Lập chuyến, gán xe có ràng buộc, màn hình điều phối, nhắc hạn giấy tờ

> Đợt 3 · Chức năng: DSP-01, DSP-02, DSP-03, FLM-01 · BR-07, BR-08, BR-09, BR-21, BR-29 (cảnh báo chưa xem) · Cần xong trước: P09 · Nhánh gợi ý: `feat/DSP-02-assign-checks`…

## Mục tiêu

Điều phối lập chuyến trên màn hình hai cột, chỉ gán được xe và tài xế đủ điều kiện (kèm lý do loại và cảnh báo phải xác nhận), xem màn hình điều phối trong ngày và việc cần xử lý; giấy tờ sắp hết hạn được nhắc và hết hạn thì chặn gán.

## Đọc trước (bắt buộc)

- `docs/02-nghiep-vu.md` BR-07, BR-08, BR-09, BR-21, BR-29; § Chuyến
- `docs/04-api-su-kien.md` § Mã lỗi (bảng "Mã lý do khi gán", `WARNINGS_NOT_ACKNOWLEDGED`), § Đơn hàng và điều phối (`/trips…`, `/eligible-*`, `/assign`, `/dispatch-board`, `/work-items`), § Danh mục và đội xe (`/fleet/expiring-documents`), § Sự kiện (`OrderCancelled`, `TripCancelled`, `DocumentExpiring`, `DocumentExpired`)
- `docs/03-co-so-du-lieu.md` § Điều phối (`work_items`: loại, mức độ), § Chỉ mục (`trips`, `work_items` một phần)
- `docs/dinh-chinh-dac-ta.md` Đ-05 (`trip_assignments`), Đ-06 (pallet chỉ cảnh báo), Đ-14 (quy tắc hạng GPLX), Đ-16 (`DRIVER_ON_LEAVE`), Đ-27 (cách trả `reasons[]`, `warnings[]`)
- `docs/bao-cao-cong-nghe.md` § 4.4 (DSP-01…03), § 4.6 (FLM-01)

## Task

### P10-T01 · DSP-01 lập chuyến đầy đủ

- `GET, POST, PUT /trips` (đọc `trip.read`, ghi `trip.dispatch`, `Idempotency-Key`): thêm/bớt đơn (chỉ đơn gán được, qua `OrderApi`), gom việc vào điểm dừng, sắp thứ tự `seq` (nút lên/xuống; kéo thả là giai đoạn 2), `planned_start_at/end_at`.
- `POST /trips/{id}/dispatch`, `/recall`, `/cancel` (huỷ khi `IN_PROGRESS` là huỷ muộn, `late_cancel`; chuyến `TRANSFERRED` không huỷ được); phát `TripCancelled` (mang `driverUserId`), `StopTaskChanged`.
- Listener `OrderCancelled` (idempotent): huỷ việc tại điểm còn hiệu lực, báo tài xế qua `TripChanged`.
- `trip_assignments` lưu mọi lần gán, kèm cảnh báo đã xác nhận.

### P10-T02 · DSP-02 `EligibilityPolicy` (domain)

- Trong `dispatch/domain`, kết quả là sealed interface (đủ điều kiện / bị loại kèm `reasons[]` / có cảnh báo kèm `warnings[]`).
- BR-07: tải lớn nhất **cộng dồn theo thứ tự điểm** (`BigDecimal`) so với tải trọng; thể tích; kiểu thùng; giấy tờ xe còn hạn **mọi ngày** của chuyến; xe không bảo dưỡng/tạm ngưng → `OVER_CAPACITY`, `OVER_VOLUME`, `BODY_TYPE_MISMATCH`, `DOCUMENT_EXPIRED`, `VEHICLE_UNAVAILABLE`.
- BR-08: dùng `LicenseClassMatcher` (P05-T07); GPLX còn hạn mọi ngày; tài xế không tạm ngưng → `LICENSE_EXPIRED`, `LICENSE_CLASS_MISMATCH`, `MISSING_VEHICLE_WEIGHT`, `DRIVER_SUSPENDED`.
- BR-09 (cảnh báo): `SCHEDULE_OVERLAP`, `NO_SHARE_CUSTOMER`, `OVER_PALLET_CAPACITY` (chỉ khi cả hai có số liệu), `DRIVER_ON_LEAVE`.
- Kiểm thử: mỗi mã lý do một ca đúng và một ca vi phạm, tên mang mã BR (vd. `BR07_blocksOverCapacityAtPeakAfterSecondPickup`, `BR07_allowsWhenUnloadBeforeNextPickup`, `BR09_warnsDriverOnLeave`, `BR09_noPalletWarningWhenDataMissing`).

### P10-T03 · DSP-02 endpoint gán

- `GET /trips/{id}/eligible-vehicles`, `/eligible-drivers` trả mỗi xe/tài xế kèm `reasons[]`, `warnings[]`; dữ liệu lấy qua `FleetApi`, `MasterdataApi`.
- `POST /trips/{id}/assign`: bị loại → 422 `VEHICLE_NOT_ELIGIBLE` / `DRIVER_NOT_ELIGIBLE` kèm `errors[]`; có cảnh báo chưa xác nhận → 409 `WARNINGS_NOT_ACKNOWLEDGED` kèm `warnings[]`, **không ghi gì**; gửi lại với `acknowledgedWarnings` thì lưu xác nhận.
- Thay chỗ đánh dấu `// P10 thêm EligibilityPolicy` của P09-T01.

### P10-T04 · FLM-01 nhắc hạn và chặn giấy tờ hết hạn

- Việc nền 06:00 (ShedLock, `@SystemOnly`): giấy tờ xe và GPLX còn `fleet.reminder_days` ngày → phát `DocumentExpiring`; hết hạn → `DocumentExpired`; `last_reminder_days` để không nhắc trùng.
- `notification` nhận hai sự kiện; `GET /fleet/expiring-documents` (`fleet.read`).
- Kiểm thử: `BR21_remindsAt30_15_7Days`, `BR21_noDuplicateReminder`, `BR21_expiredDocumentBlocksAssignment` (qua BR-07/BR-08).

### P10-T05 · DSP-03 việc cần xử lý và màn hình điều phối

- `dispatch.work_items` đúng DDL (loại, mức độ, trạng thái); `GET /work-items` (`trip.read`), `POST /work-items/{id}/assign`, `/close` (`workitem.handle`).
- Việc nền mỗi phút (BR-29): chuyến `DISPATCHED` chưa có `first_seen_at` sau `dispatch.unseen_alert_min` → WorkItem `TRIP_UNSEEN` (một việc cho mỗi lần gửi, Đ-38).
- `GET /dispatch-board?date=`: đơn chờ, chuyến trong ngày, xe. Chuyến đọc bằng một truy vấn trong `dispatch`; đơn chờ và xe qua `OrderApi`, `FleetApi` vì không JOIN xuyên schema (Đ-38).
- Kiểm thử: `BR29_createsTripUnseenAfterThreshold`, `BR29_noAlertWhenSeen`; `EXPLAIN` của dispatch-board dùng chỉ mục.

### P10-T06 · Màn hình điều phối

- Hai cột đơn chờ ↔ chuyến đang lập; danh sách xe/tài xế đủ điều kiện hiện lý do loại; hộp xác nhận cảnh báo → `acknowledgedWarnings`; lịch xe theo ngày; danh sách việc cần xử lý; bảng giấy tờ sắp hết hạn có màu theo mức. Tạm làm mới bằng `refetchInterval` (SSE ở P12).
- Playwright luồng 2 (gán xe quá tải bị chặn, gán đúng thì gửi được) và luồng 10 (giấy tờ hết hạn: xe biến mất khỏi danh sách, có thông báo).

## Tiêu chí ra phase

- [x] Mọi mã lý do của BR-07/08/09 có ca đúng và vi phạm; BR-21, BR-29 xanh.
- [x] 422/409 đúng định dạng ví dụ ở tab 4.
- [ ] Playwright luồng 2 và 10 xanh. (Đã viết `e2e/dispatch.spec.ts`, `e2e/expiring-documents.spec.ts`; chưa chạy vì máy chưa có Docker và CI chưa chạy Playwright.)

## Điểm chặn / câu hỏi

- `license_class_rules` vẫn chờ đối chiếu luật (P05); BR-08 chạy được với dữ liệu hiện có, nhưng không phát hành production trước khi đối chiếu xong.
- (Để lại từ P09) `order` bỏ qua `StopTaskChanged` cũ hơn theo `occurredAt` (Đ-37), nên hai sự kiện cùng thời điểm thì sự kiện đến sau thắng. Khi chuyển việc sang chuyến khác trong một giao dịch, không phát `TRANSFERRED`/`CANCELLED` cho điểm đã có việc mới, hoặc cho việc mới `occurredAt` lớn hơn.
