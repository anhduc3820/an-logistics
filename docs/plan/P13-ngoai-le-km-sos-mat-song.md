# P13 · Ngoại lệ, hàng còn trên xe, km, sự cố/SOS, mất sóng hoàn chỉnh

> Đợt 4 · Mốc M5 (cuối tuần 12) · Chức năng: DRV-06, DRV-07, DRV-08, DRV-09 · BR-06 (Đ-17), BR-13, BR-14 · Cần xong trước: P11, P12-T01 · Nhánh gợi ý: `feat/DRV-06-*`…`feat/DRV-09-*`

## Mục tiêu

Tài xế ghi được mọi tình huống ngoài kế hoạch (thiếu/thừa/hỏng, giao thất bại, sự cố, SOS) và kết thúc chuyến bằng km cuối; máy chủ sinh việc cần xử lý đúng người, xử lý hàng còn trên xe, đo quãng đường, tính dữ kiện phát sinh; toàn bộ app chạy đúng khi mất sóng cả chuyến.

## Đọc trước (bắt buộc)

- `docs/05-ung-dung-tai-xe.md` § Loại sự kiện (`TASK_ISSUE_REPORTED`, `TASK_FAILED`, `TRIP_COMPLETED`, `INCIDENT_REPORTED`, `SOS_RAISED`), § SOS (Đ-19), § Gói gửi và kết quả, § Cài đặt, lưu trữ và cập nhật (426)
- `docs/02-nghiep-vu.md` BR-06, BR-13, BR-14; § Dữ kiện phát sinh (bảng cách tính)
- `docs/dinh-chinh-dac-ta.md` Đ-05 (DDL `stop_issues`, `stop_issue_items`, `incidents`, `billable_facts`), Đ-07, Đ-08 (`BillableFactsRecorded` có `revision`), Đ-12 (loại ngoại lệ hợp lệ theo loại điểm), Đ-17 (ba cách xử lý hàng còn trên xe), Đ-19 (danh sách trực, số gọi trực, leo thang), Đ-24 (`TripDistanceMeasured`)
- `docs/04-api-su-kien.md` § Sự kiện (`StopIssueReported`, `IncidentReported`, `SosRaised`, `SosEscalated`, `TripCompleted`, `TripDistanceMeasured`, `BillableFactsRecorded`, `DataAnomalyDetected`), `/work-items/{id}/resolve-return`
- `docs/bao-cao-cong-nghe.md` § 4.3 (ORD-04), § 4.5 (DRV-06…09)
- `docs/06-tich-hop-ben-ngoai.md` § Thiết bị giám sát hành trình (`VehiclePositionProvider.distanceKm`)

## Task

### P13-T01 · DRV-06 ngoại lệ tại điểm và giao thất bại

- `execution.stop_issues`, `stop_issue_items` theo Đ-05; bộ xử lý `TASK_ISSUE_REPORTED` (điểm `IN_SERVICE`; `issueType` hợp lệ với loại điểm theo Đ-12; số lượng theo dòng hàng nếu có) → việc `DONE_WITH_ISSUES`; `TASK_FAILED` (lý do nhóm `FAILED`, `failureParty`, ảnh) → việc `FAILED`.
- Phát `StopIssueReported` → `dispatch` tạo WorkItem `STOP_ISSUE` có người phụ trách; `notification` báo.
- Kiểm thử: `BR13_rejectsIssueTypeInvalidForPointType`, `BR13_createsWorkItemPerIssue`, `BR13_recordsQuantitiesPerOrderItem`, `BR06_failedDeliveryRequiresReasonAndPhoto`.

### P13-T02 · Hàng còn trên xe (Đ-17, BR-06)

- Giao thất bại, từ chối một phần, huỷ muộn sau khi đã lấy hàng → WorkItem về hàng còn trên xe.
- `POST /work-items/{id}/resolve-return` (`workitem.handle`), `mode = ATTACH_TO_TRIP | REDELIVER | MANUAL`: `ATTACH_TO_TRIP` gọi `OrderApi.createReturnOrder`, thêm việc lấy `DONE` ngay (`origin_event_id`, số lượng = phần chênh) và điểm giao vào chuyến đang chạy trong **một** giao dịch; tham số `dispatch.return_auto_attach`. Tài xế thấy thay đổi qua `/driver/trips?since=`.
- Kiểm thử: mỗi ca ở Đ-17 một kiểm thử mang `BR06_…`; Playwright luồng 6 (giao thiếu một dòng; giao thất bại rồi tạo đơn trả; khách hẹn lại).

### P13-T03 · DRV-07 kết thúc chuyến, đo quãng đường, dữ kiện phát sinh

- Bộ xử lý `TRIP_COMPLETED`: chuyến `IN_PROGRESS` hoặc `TRANSFERRED`; mọi điểm đã kết thúc (điểm `TRANSFERRED` tính là kết thúc); km cuối ≥ km đầu + ảnh, hoặc `odometerBroken` → dùng km thiết bị. `dispatch` phát `TripCompleted` mang đủ dữ liệu Đ-07/Đ-24.
- `tracking` nhận `TripCompleted`: quãng đường cả chuyến và từng chặng (`VehiclePositionProvider.distanceKm`, không có thì `ST_Length` trên điểm đã lưu), phát `TripDistanceMeasured` (hoặc cờ `distance_unavailable`).
- `execution` nhận `TripDistanceMeasured`: BR-14 lệch quá `odometer.deviation_pct` → cờ `odometer_anomaly` + `DataAnomalyDetected`; tính `billable_facts` theo bảng tab 2 § Dữ kiện phát sinh (km có hàng/rỗng theo tải tích luỹ, số điểm, chờ, bốc/dỡ, qua đêm giờ Việt Nam, giao lại, huỷ muộn, hàng hoàn, khối lượng, loại xe thực dùng); phát `BillableFactsRecorded` kèm `revision`.
- Kiểm thử: `BR14_endKmMustBeAtLeastStartKm`, `BR14_flagsDeviationOver15Pct`, `BR14_noFlagWithinThreshold`, `BR14_brokenOdometerUsesDeviceKm`; mỗi dòng bảng dữ kiện một kiểm thử (gồm ca thiếu dữ liệu).

### P13-T04 · DRV-08 sự cố và SOS

- `execution.incidents`; `INCIDENT_REPORTED` (lý do nhóm `INCIDENT`) → `IncidentReported`; `SOS_RAISED` → `SosRaised`. Cả hai chỉ khi đang trong ca.
- `dispatch` tạo WorkItem (`INCIDENT`; `SOS` mức `CRITICAL`); `notification` đẩy ngay tới mọi người có `workitem.handle` và `sos.oncall_user_ids`; việc nền mỗi phút: SOS chưa ai nhận sau `sos.escalate_after_min` → `SosEscalated` **đúng một lần** → đẩy cho người có `sos.escalation`.
- Kiểm thử: đẩy tới đủ người xử lý và danh sách trực; leo thang đúng một lần; sự kiện phát lại không đẩy trùng.

### P13-T05 · DRV-09 mất sóng hoàn chỉnh và các màn hình còn lại

- PWA: màn hình ngoại lệ (loại hợp lệ theo loại điểm, số lượng theo dòng hàng), giao thất bại, km cuối kèm ảnh và tuỳ chọn "Đồng hồ hỏng", sự cố, nút SOS cố định giữ 2 giây, sau khi gửi luôn hiện nút "Gọi trực ngay" (`tel:` số `sos.hotline` trong `meta`); mất sóng thì báo "Chưa gửi được – hãy gọi số trực" ngay.
- Xử lý 426 trên `events:batch`: xoá hàng chờ theo `results` rồi chặn màn hình bằng thông báo cập nhật (Đ-03); `REJECTED` giữ lại và gửi client-log.
- Kiểm thử Vitest + `fake-indexeddb` cho mọi loại sự kiện mới; Playwright luồng 3 (đủ, có kết thúc chuyến) và luồng 4 (mất mạng từ điểm 2 đến hết chuyến rồi có mạng lại) với `setOffline`.

### P13-T06 · jqwik toàn bộ loại sự kiện

- Mở rộng bộ sinh của P11-T04 cho mọi `type` ở tab 5 (trừ `LOCATION_SAMPLES`): gửi lặp, đảo thứ tự, xen thao tác điều phối → trạng thái cuối và tập `driver_events` như nhau.

## Tiêu chí ra phase

- [ ] BR-06 (Đ-17), BR-13, BR-14 có ca đúng và vi phạm; jqwik toàn bộ xanh.
- [ ] Máy thật: chế độ máy bay 30 phút, làm hết 3 điểm, bật mạng → mọi thao tác lên trong 2 phút, không mất, không trùng; tắt hẳn app khi còn việc chờ, mở lại sau 1 giờ vẫn gửi được (tab 5 § Thử trên thiết bị).
- [ ] Playwright luồng 3, 4, 6 xanh. Demo M5.

## Điểm chặn / câu hỏi

- `sos.hotline` và `sos.oncall_user_ids` phải được chủ dự án/khách nhập trên `staging` trước demo.
- (Để lại từ P08) `OrderCompleted` mới mang khối lượng theo đơn, chưa mang khối lượng thực giao (Đ-07); nguồn là ngoại lệ tại điểm. Đơn trả một phần đang để trống tổng khối lượng; đơn trả chưa chép dòng hàng.
