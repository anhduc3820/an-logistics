# P14 · Thiết bị GSHT, xe thuê ngoài, nhập bù, chứng từ gốc

> Đợt 5 · Chức năng: TRK-02, DSP-05, DSP-06, DOC-01 · BR-18, BR-20 · Cần xong trước: P13 · Nhánh gợi ý: `feat/TRK-02-*`, `feat/DSP-05-*`, `feat/DSP-06-*`, `feat/DOC-01-*`

## Mục tiêu

Vị trí liên tục của xe lấy từ API thiết bị giám sát hành trình; chuyến xe thuê ngoài chạy được không cần tài khoản tài xế; điều phối nhập bù thay tài xế qua đúng luồng sự kiện; văn phòng theo dõi chứng từ gốc tới khi nhận và trả khách. Bắt đầu thực địa với 3–5 tài xế.

## Đọc trước (bắt buộc)

- `docs/06-tich-hop-ben-ngoai.md` § Thiết bị giám sát hành trình, § Kiểm thử tích hợp; `docs/adr/ADR-08-vi-tri-tu-thiet-bi-gsht.md`
- `docs/03-co-so-du-lieu.md` § Vị trí (`tracking`); `docs/dinh-chinh-dac-ta.md` Đ-05 (`tracking.device_mappings`, `trip_tracks`, `provider_raw_samples`, `documents.paperwork`)
- `docs/02-nghiep-vu.md` § Chuyến (nhánh thuê ngoài), BR-18, BR-20; § Thuật ngữ (Carrier, Paperwork, backfilled)
- `docs/04-api-su-kien.md` § Đơn hàng và điều phối (`/trips` `kind=OUTSOURCED`, `/backfill-events`), § Theo dõi… (`/tracking/device-mappings`, `/paperwork…`), § Sự kiện (`VehiclePositionStale`, `OrderCreated`, `StopTaskCompleted`, `PaperworkStatusChanged`)
- `docs/dinh-chinh-dac-ta.md` Đ-12 (nhóm lý do `BACKFILL`), Đ-24 (endpoint nhập bù thuộc `execution`)
- `docs/bao-cao-cong-nghe.md` § 4.4 (DSP-05, DSP-06), § 4.6 (TRK-02, DOC-01)

## Task

### P14-T01 · TRK-02 kết nối thiết bị GSHT

- `VehiclePositionProvider` interface (vị trí theo lô, `distanceKm`), `SimulatedPositionProvider` (xe giả chạy trên tuyến thật cho `staging`), adapter thật bằng `RestClient` + Resilience4j **khi ADR-08 đã chọn nhà cung cấp**.
- Việc nền mỗi `tracking.poll_interval_s` (ShedLock): ghi theo lô bằng `JdbcClient` `ON CONFLICT DO NOTHING` vào `location_points` (nguồn `DEVICE`, **không** qua outbox), upsert `vehicle_last_positions`, phát tin `position` qua SSE; mẫu phản hồi thô vào `provider_raw_samples` (dọn > 7 ngày ở P17).
- Số đo `tms.*` cho nguồn vị trí và cảnh báo "không có dữ liệu mới 15 phút trong giờ chạy" trong `infra/terraform/modules/tms-env/alarms.tf` (tab 8).
- `tracking.device_mappings`, `GET, PUT /tracking/device-mappings` (`fleet.write`).
- Xe đang có chuyến mà không có vị trí mới quá `tracking.stale_alert_min` → `VehiclePositionStale` → `dispatch` tạo WorkItem `DATA_ANOMALY`.
- Kiểm thử: WireMock với phản hồi thật ghi ở M2 (lỗi 5xx, hết giờ, dữ liệu trùng); cảnh báo vị trí cũ quá 10 phút.

### P14-T02 · DSP-05 chuyến xe thuê ngoài

- `kind = OUTSOURCED`: chọn nhà xe, chép biển số và tên/số điện thoại tài xế dạng chữ (gợi ý từ `carrier_vehicles`, `carrier_drivers`); bỏ qua `DISPATCHED`/`ACCEPTED`, điều phối chuyển thẳng `DRAFT → IN_PROGRESS`; mốc giờ nhập qua nhập bù (T03).
- Kiểm thử: máy trạng thái thuê ngoài; ràng buộc `check` của `trips` (thuê ngoài không có `driver_id`).

### P14-T03 · DSP-06 nhập bù thay tài xế (BR-18)

- `POST /trips/{id}/backfill-events` thuộc `execution` (`trip.backfill`): cùng định dạng và **cùng** `DriverEventProcessor` với `source = BACKFILL`; bắt buộc lý do nhóm `BACKFILL` và ≥ 1 ảnh chứng từ; cờ `backfilled` trên sự kiện, điểm, việc.
- Kiểm thử: `BR18_backfillRequiresReasonAndDocumentPhoto`, `BR18_backfillFlagsStopAndTask`, `BR18_onlyBackfillPermissionCanBackfill`.

### P14-T04 · DOC-01 chứng từ gốc (BR-20)

- `documents.paperwork`; aggregate `Paperwork` với máy trạng thái `NOT_COLLECTED → COLLECTED_BY_DRIVER → RECEIVED_BY_OFFICE → RETURNED_TO_CUSTOMER` (bước cuối chỉ khi khách yêu cầu trả), `NOT_REQUIRED` khi khách không yêu cầu.
- Listener `OrderCreated` (tạo bản ghi theo `paperwork_required`, `paperwork_return_required`), `StopTaskCompleted` (`paperworkCollected`); phát `PaperworkStatusChanged`.
- `GET /paperwork?status=&driverId=&customerId=` (`paperwork.read`), `POST /paperwork/{orderId}/receive`, `/return-to-customer` (`paperwork.office`).
- Kiểm thử: `BR20_cannotSkipStep`, `BR20_returnOnlyWhenCustomerRequires`, `BR20_notRequiredWhenCustomerDoesNotNeedPaperwork`.

### P14-T05 · Màn hình

- Gắn mã thiết bị với xe; biểu mẫu chuyến thuê ngoài; dòng thời gian chuyến để nhập bù (bắt buộc lý do và ảnh); danh sách đơn còn nợ chứng từ theo tài xế và theo khách, nút "Đã nhận" / "Đã trả khách".
- Playwright luồng 8 (phần chuyến thuê ngoài và nhập bù; phần bảng kê ở P15).

### P14-T06 · Thực địa với 3–5 tài xế

- Chủ dự án tổ chức; agent chuẩn bị `staging` (dữ liệu thật đã ẩn danh nếu cần), theo dõi client-logs, gom lỗi thành issue có mã chức năng.

## Tiêu chí ra phase

- [ ] BR-18, BR-20 có ca đúng và vi phạm.
- [ ] `SimulatedPositionProvider` chạy xe giả trên bản đồ `staging`.
- [ ] Danh sách lỗi thực địa được ghi nhận, phân loại theo phase sửa.

## Điểm chặn / câu hỏi

- ADR-08 (API thiết bị GSHT, kết luận ở M2): chặn adapter thật; nếu nhà cung cấp không có API thì làm theo hướng "Nếu khác thì" ở tab 00 § Phạm vi và báo chủ dự án.
