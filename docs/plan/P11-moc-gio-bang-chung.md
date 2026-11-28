# P11 · Mốc giờ tại điểm, bằng chứng, dẫn đường

> Đợt 3 · Mốc M4 (cuối tuần 10) · Chức năng: DRV-03, DRV-04, DRV-05 · BR-10, BR-11, BR-12 (BR-15, BR-17 đã có ở P07) · Cần xong trước: P09 (P10 cho luồng đầu cuối) · Nhánh gợi ý: `feat/DRV-04-*`, `feat/DRV-05-*`

## Mục tiêu

Tài xế bắt đầu chuyến, đến điểm, bốc/dỡ, hoàn thành việc với đủ bằng chứng (ảnh chụp trong app, chữ ký, tên người nhận), rời điểm, bỏ qua hoặc đổi thứ tự điểm, mở dẫn đường. Máy chủ ghi đúng mốc giờ, kiểm vùng địa lý, kiểm bằng chứng theo yêu cầu đã chép vào việc.

## Đọc trước (bắt buộc)

- `docs/05-ung-dung-tai-xe.md` § Loại sự kiện (`TRIP_STARTED`, `STOP_ARRIVED`, `STOP_WORK_STARTED`, `TASK_COMPLETED`, `STOP_SKIPPED`, `STOPS_REORDERED`, `STOP_DEPARTED`), § Ảnh và chữ ký, § Vị trí điện thoại
- `docs/02-nghiep-vu.md` § Điểm dừng và việc tại điểm (kể cả quay lại điểm `SKIPPED`, Đ-29), BR-10, BR-11, BR-12, BR-14 (phần km đầu), BR-27 (mở ca)
- `docs/03-co-so-du-lieu.md` § Điều phối (`stops`: `geofence_radius_m`, `geofence_mismatch`, mốc giờ; `stop_tasks`: yêu cầu bằng chứng), § Thực hiện chuyến (`proofs`, `event_locations`)
- `docs/dinh-chinh-dac-ta.md` Đ-03 (`capture_fallback`), Đ-07 (dữ liệu `StopTaskCompleted`), Đ-24 (BR-12 đọc yêu cầu từ việc tại điểm qua `DispatchApi`), Đ-29
- `docs/04-api-su-kien.md` § Dành cho tài xế (`/driver/uploads`), § Sự kiện (`TripStarted`, `StopTaskChanged`, `StopTaskCompleted`)
- `docs/bao-cao-cong-nghe.md` § 4.5 (DRV-03, DRV-04, DRV-05)

## Task

### P11-T01 · Bắt đầu chuyến và mốc giờ tại điểm

- Bộ xử lý `TRIP_STARTED` (bắt buộc `odometerKm` + ảnh; chuyến `IN_PROGRESS` qua `DispatchApi`; mở ca nếu chưa có, BR-27; `dispatch` phát `TripStarted`, `StopTaskChanged`), `STOP_ARRIVED`, `STOP_WORK_STARTED` (`handledBy`), `STOP_DEPARTED`, `STOP_SKIPPED` (lý do nhóm `SKIP`), `STOPS_REORDERED` (ghi thứ tự thực tế, giữ thứ tự kế hoạch).
- Trạng thái điểm dừng nằm ở `dispatch.stops`; `execution` gọi `DispatchApi` để áp mốc. Trạng thái điểm tính từ các việc (bỏ qua việc `TRANSFERRED`).
- BR-10: khoảng cách Haversine thuần Java trong `domain/`, bán kính của điểm hoặc `geofence.default_radius_m`; ngoài vùng hoặc không có toạ độ → vẫn ghi, cờ `geofence_mismatch` → `APPLIED_WITH_FLAGS`.
- BR-11: sai thứ tự `ARRIVED → WORK_STARTED → … → DEPARTED` → vẫn ghi, cờ `out_of_order`.
- Kiểm thử: `BR10_flagsOutsideGeofence`, `BR10_noFlagInsideLocationRadius`, `BR10_usesDefaultRadiusWhenLocationHasNone`, `BR10_recordsWithoutCoordinates`, `BR11_flagsOutOfOrder`, `BR11_skipThenReturnGoesToArrived`, `BR14_startRequiresOdometerAndPhoto`.

### P11-T02 · Tải ảnh lên S3

- `POST /driver/uploads` (`driver.self`): URL PUT ký sẵn đúng khoá `proofs/{company}/{yyyy}/{mm}/{proof_id}.jpg`, đúng `Content-Type`, ≤ 2 MB, checksum SHA-256, hết hạn 15 phút (`S3Presigner`).
- Khi nhận sự kiện có `photoKeys`: `HeadObject` kiểm tồn tại, checksum, kiểu file thật (magic bytes); chưa có ảnh → `REJECTED` (không lưu, gửi lại được, Đ-02).
- Kiểm thử trên RustFS (Đ-30): ảnh sai checksum, sai kiểu, quá cỡ đều bị từ chối.

### P11-T03 · Hoàn thành việc và bằng chứng (BR-12)

- Bộ xử lý `TASK_COMPLETED`: điểm phải `IN_SERVICE`; đọc yêu cầu bằng chứng của **việc tại điểm** qua `DispatchApi` (không đọc `masterdata`); thiếu → `PROOF_REQUIRED`; tạo `Proof` (PHOTO, SIGNATURE, DOCUMENT_PHOTO, cờ `capture_fallback`), toạ độ vào `event_locations`.
- `dispatch` cập nhật việc `DONE`, phát `StopTaskChanged` và `StopTaskCompleted` mang đủ dữ liệu Đ-07 (kết quả, mốc giờ, người nhận, `[{proofId, kind, s3Key}]`, `paperworkCollected`, `backfilled`).
- Kiểm thử: `BR12_blocksMissingPhotos`, `BR12_blocksMissingSignature`, `BR12_blocksMissingRecipientName`, `BR12_usesRequirementCopiedAtDispatch` (khách đổi yêu cầu sau khi gửi chuyến không ảnh hưởng).

### P11-T04 · jqwik cho máy trạng thái điểm và chuyến

- Sinh chuỗi sự kiện ngẫu nhiên cho một chuyến (đúng thứ tự, đảo thứ tự, gửi lặp, mất một phần rồi gửi lại): trạng thái cuối giống nhau, không mất sự kiện, mọi sự kiện hợp lệ được ghi (BR-15, BR-16 phần "không từ chối vì trạng thái đã đổi").

### P11-T05 · PWA: màn hình tại điểm, camera, chữ ký, dẫn đường

- DRV-03: nút mở `https://www.google.com/maps/dir/?api=1&destination={lat},{lon}&travelmode=driving`.
- Màn hình điểm: nút lớn cuối màn hình theo thứ tự mốc; ghi sự kiện + cập nhật bản sao trong cùng giao dịch Dexie; bỏ qua/đổi thứ tự kèm lý do.
- Camera: `getUserMedia({video:{facingMode:'environment'}})`, không có nút chọn ảnh thư viện; canvas thu cạnh dài 1.600 px, JPEG 0,75; in giờ, toạ độ, mã chuyến lên ảnh; `crypto.subtle` SHA-256; lưu `blobs` với khoá S3 định sẵn; dự phòng `<input type="file" accept="image/*" capture="environment">` → `captureFallback`.
- Chữ ký bằng `signature_pad`, PNG nền trong suốt; bộ đồng bộ tải ảnh trước, sự kiện chỉ gửi khi mọi ảnh nó tham chiếu đã lên S3.
- Kiểm thử Vitest: xử lý ảnh, thứ tự ảnh → sự kiện; Playwright luồng 3 (đủ: nhận, giấy vận tải khi máy bay, bắt đầu, làm hết các điểm với đủ bằng chứng; kết thúc chuyến bật ở P13).

## Tiêu chí ra phase

- [ ] BR-10, BR-11, BR-12 có ca đúng và vi phạm; jqwik xanh.
- [ ] Máy thật: chụp 20 ảnh liên tiếp, mỗi ảnh < 2 giây, không tràn bộ nhớ (tab 5 § Thử trên thiết bị).
- [ ] Demo M4: lập chuyến có kiểm tra → tài xế làm đủ các điểm với bằng chứng.
