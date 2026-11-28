# P12 · Luồng SSE, bản đồ đội xe, đổi xe, xung đột đồng bộ

> Đợt 4 · Chức năng: TRK-01, DSP-04 · BR-16, BR-26 · Cần xong trước: P10, P11 · Nhánh gợi ý: `feat/TRK-01-*`, `feat/DSP-04-*`, `feat/DRV-09-sync-conflict`

## Mục tiêu

Màn hình điều phối và bản đồ cập nhật trực tiếp qua SSE; điều phối thấy vị trí mới nhất của cả đội xe; xe hỏng giữa đường thì chuyển các điểm chưa làm sang chuyến khác; sự kiện tài xế đến sau khi điều phối đã đổi chuyến được giữ lại và sinh việc cần xử lý.

## Đọc trước (bắt buộc)

- `docs/04-api-su-kien.md` § Cập nhật trực tiếp cho màn hình điều phối, § Theo dõi… (`/fleet-map`, `/stream`), § Sự kiện (`TripTransferred`, `SyncConflictDetected`, `PhoneLocationsRecorded`, `ConsentGranted/Withdrawn`)
- `docs/adr/ADR-12-cap-nhat-truc-tiep-bang-sse.md`, `ADR-09-nen-ban-do-pmtiles-maplibre.md`, `ADR-20-redis-cache-va-kenh-tin.md`
- `docs/06-tich-hop-ben-ngoai.md` § Nền bản đồ
- `docs/03-co-so-du-lieu.md` § Vị trí (`tracking`): `location_points` phân vùng, `vehicle_last_positions`; § Khối lượng, phân vùng và thời hạn lưu
- `docs/02-nghiep-vu.md` BR-16, BR-26; § Chuyến (`TRANSFERRED`)
- `docs/dinh-chinh-dac-ta.md` Đ-04, Đ-09 (hàm phân vùng), Đ-24 (bản đồ ghép với dispatch-board theo `vehicleId`)
- `docs/bao-cao-cong-nghe.md` § 4.4 (DSP-03 SSE, DSP-04), § 4.6 (TRK-01), § 5 (`SseHub`)
- `docs/07-bao-mat.md` § Dữ liệu cá nhân (vị trí: ai được xem, `PERSONAL_DATA_VIEWED` khi mở lịch sử vị trí của chuyến)

## Task

### P12-T01 · `SseHub` và `GET /stream`

- `SseHub` trong `shared`: nhận tin **sau commit**, phát qua Redis pub/sub kênh `tms:{env}:sse`; máy giữ kết nối của người dùng thì gửi; `SseEmitter` trên virtual threads; heartbeat 25 giây; các loại tin `position`, `trip`, `work-item`, `heartbeat` (tab 4).
- `GET /stream` (`@RequiresPermission(anyOf = {MAP_VIEW, TRIP_READ})`); Caddy `flush_interval -1` đã có từ P03.
- Phát tin `trip` khi trạng thái chuyến/điểm hiện tại đổi, `work-item` khi việc cần xử lý mới hoặc đổi.
- Kiểm thử: tin bị mất không làm sai dữ liệu (giao diện tải lại qua API); Redis tắt thì luồng chỉ mất tin, API vẫn đúng.

### P12-T02 · `tracking`: bảng vị trí và nhận vị trí điện thoại

- `tracking.location_points` phân vùng theo tháng + `ensure_location_partitions`, `drop_location_partition` (`SECURITY DEFINER`) + việc nền 02:00 tạo trước 2 tháng; `tracking.vehicle_last_positions` (upsert).
- Bảng tra cứu đồng ý của `tracking` (listener `ConsentGranted/Withdrawn`); listener `PhoneLocationsRecorded` ghi nguồn `PHONE` chỉ khi còn đồng ý (BR-28).
- `GET /fleet-map` (`map.view`): chỉ vị trí mới nhất mỗi xe, một truy vấn SQL; phát tin `position` qua SSE.
- Kiểm thử: `BR28_trackingDropsPhonePointsAfterWithdraw`; không cache vị trí trong Redis (ADR-20).

### P12-T03 · Bản đồ và cập nhật trực tiếp trên web

- MapLibre + PMTiles trên S3; một nguồn GeoJSON cập nhật tại chỗ bằng `setData`; trạng thái chuyến và điểm kế tiếp lấy từ `/dispatch-board`, ghép theo `vehicleId`; hiện nguồn và thời điểm vị trí; ghi công OSM.
- `EventSource` → `invalidateQueries` cho dispatch-board, work-items, bản đồ; bỏ `refetchInterval` tạm của P10.
- Kiểm thử: 30 xe cập nhật mỗi 30 giây mà giao diện không giật (đo bằng Playwright + dữ liệu giả).

### P12-T04 · DSP-04 đổi xe/tài xế và chuyển chuyến (BR-26)

- `POST /trips/{id}/assign` trên chuyến đã gửi/đang chạy: đổi xe, rơ-moóc, tài xế (vẫn qua `EligibilityPolicy`), tăng số phiên bản giấy vận tải, phát `TripChanged`.
- `POST /trips/{id}/transfer`: các việc chưa làm sang chuyến mới `DRAFT` có `transferred_from_trip_id`; việc cũ `TRANSFERRED`, điểm cũ `TRANSFERRED` khi mọi việc đã chuyển; chuyến cũ `TRANSFERRED`, rồi `COMPLETED` khi tài xế kết thúc phần đã làm (Đ-04); phát `TripTransferred`, `StopTaskChanged`.
- Kiểm thử: `BR26_transfersUnfinishedTasksToNewDraftTrip`, `BR26_oldTripTransferredThenCompleted`, `BR26_transferredTripCannotBeCancelled`; Playwright luồng 7.

### P12-T05 · Xung đột đồng bộ (BR-16)

- Sự kiện tài xế đến cho điểm/việc đã bị điều phối huỷ, chuyển hoặc đổi: **vẫn ghi**, giữ kết quả của tài xế, trả `CONFLICT`, phát `SyncConflictDetected` → `dispatch` tạo WorkItem `SYNC_CONFLICT`.
- PWA hiện "Điều phối sẽ kiểm tra" khi nhận `CONFLICT`.
- Kiểm thử: `BR16_eventForCancelledStopCreatesSyncConflict`, `BR16_driverEventNeverUpdatedOrDeleted`; jqwik thêm thao tác điều phối xen giữa chuỗi sự kiện tài xế; Playwright luồng 5.

## Tiêu chí ra phase

- [ ] BR-16, BR-26 có ca đúng và vi phạm.
- [ ] SSE chạy qua Caddy trên `staging`; tắt Redis không làm sai dữ liệu.
- [ ] Playwright luồng 5 và 7 xanh.

## Điểm chặn / câu hỏi

- File PMTiles Việt Nam trên bucket tĩnh `staging` (chủ dự án tải lên nếu agent không có quyền ghi S3).
