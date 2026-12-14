# 10. Kế hoạch đợt & truy vết

Phát triển chia 8 đợt từ tuần 4 đến tuần 17, làm phần lõi và phần rủi ro cao trước, giao diện sau. Mỗi đợt kết thúc bằng demo trên `staging`; các mốc M3–M6 là điểm khách hàng nghiệm thu từng phần (kế hoạch, mục 9).

*8 đợt phát triển · tuần 4–17*

```mermaid
gantt
  dateFormat  X
  axisFormat  T%s
  section Đợt
  Đợt 0 · nền tảng, hạ tầng        :d0, 4, 5
  Đợt 1 · tài khoản, danh mục, vỏ PWA :d1, 5, 7
  Đợt 2 · đơn hàng, chuyến của tài xế :d2, 7, 9
  Đợt 3 · điều phối, mốc giờ, bằng chứng :d3, 9, 11
  Đợt 4 · bản đồ, ngoại lệ, mất sóng :d4, 11, 13
  Đợt 5 · GSHT, thuê ngoài, nhập bù, chứng từ :d5, 13, 15
  Đợt 6 · bảng kê, chốt kỳ, báo cáo :d6, 15, 17
  Đợt 7 · hoàn thiện, kiểm thử tải  :d7, 17, 18
  section Mốc
  M2 :milestone, 5, 0
  M3 :milestone, 9, 0
  M4 :milestone, 11, 0
  M5 :milestone, 13, 0
  M6 :milestone, 18, 0
```

## Nội dung từng đợt

| Đợt | Tuần | Máy chủ & web điều phối | Ứng dụng tài xế | Chức năng xong | Mốc |
| --- | --- | --- | --- | --- | --- |
| 0 | 4 | Khởi tạo bằng Spring Initializr với Maven, Java 25, Spring Boot 4.1 (Đ-21); Terraform mức A + staging, CI/CD, sao lưu, giám sát; khung 14 phân hệ (Đ-01) với sự kiện giữa phân hệ trong `shared.events` và quy tắc ArchUnit về quyền phát (ADR-24), migration nền, nhật ký thao tác, outbox sự kiện; Redis trong Compose (ADR-20); dựng phân quyền jCasbin (adapter trên `JdbcClient`, watcher Redis, bốn đánh dấu use case, quy tắc ArchUnit) trước use case đầu tiên (ADR-18, ADR-21, ADR-25); ghim phiên bản thư viện; chọn thư viện Web Push | Hoàn tất thử trên thiết bị (bắt đầu từ tuần 2) | PLT-04 | M2 (cuối T4) |
| 1 | 5–6 | Đăng nhập, phiên, vai trò và quyền, cài đặt, danh mục lý do; toàn bộ danh mục; nhập dữ liệu ban đầu từ Excel của khách | Vỏ PWA, đăng nhập, cài vào màn hình chính, đồng ý xử lý dữ liệu, ca làm việc, khung IndexedDB và bộ đồng bộ | PLT-01, PLT-02, PLT-05, PLT-06, MDM-01–MDM-07, DRV-01 | |
| 2 | 7–8 | Tạo, tách, sửa, huỷ, hẹn lại đơn, giao thất bại, tìm kiếm; mẫu bảng kê dựng từ dữ liệu thử để kế toán duyệt | Thông báo đẩy, danh sách và chi tiết chuyến, nhận/từ chối, màn hình giấy vận tải xem khi mất sóng (Đ-18) | ORD-01–ORD-05, PLT-03, DRV-02 | M3 (cuối T8) |
| 3 | 9–10 | Lập chuyến, gán xe có kiểm tra ràng buộc, màn hình điều phối, việc cần xử lý, nhắc hạn giấy tờ | Dẫn đường, mốc giờ tại điểm, bằng chứng (camera, chữ ký) | DSP-01, DSP-02, DSP-03, FLM-01, DRV-03, DRV-04, DRV-05 | M4 (cuối T10) |
| 4 | 11–12 | Bản đồ đội xe, luồng SSE, đổi xe/tài xế, xử lý xung đột đồng bộ, hàng còn trên xe (Đ-17) | Ngoại lệ, km, sự cố/SOS (số gọi trực, Đ-19), hoạt động khi mất sóng hoàn chỉnh | TRK-01, DSP-04, DRV-06–DRV-09 | M5 (cuối T12) |
| 5 | 13–14 | Kết nối GSHT, chuyến xe thuê ngoài, nhập bù, chứng từ gốc | Xác nhận đã thu chứng từ; bắt đầu thực địa với 3–5 tài xế | TRK-02, DSP-05, DSP-06, DOC-01 | |
| 6 | 15–16 | Bảng kê hoàn chỉnh, xuất Excel/PDF, chốt kỳ có phiên bản, báo cáo vận hành; chốt thư viện PDF (ADR-17) và in giấy vận tải PDF (Đ-18) | Sửa lỗi từ thực địa | RPT-01, RPT-02, RPT-03 | |
| 7 | 17 | Kiểm thử tải, bổ sung kiểm thử, khôi phục thử, tài liệu API và vận hành, hướng dẫn sử dụng | Hoàn thiện, phát hành cho toàn bộ tài xế | (đủ 40) | M6 (cuối T17) |

Quy tắc sắp việc trong một đợt: máy chủ và kiểm thử quy tắc trước, API sau, giao diện cuối. Chức năng chưa đạt Definition of Done (tab 9) thì chuyển sang đợt sau và dùng thời gian dự phòng tuần 18–20, không cắt kiểm thử để kịp ngày.

## Truy vết chức năng

Mỗi chức năng giai đoạn 1 gắn với đúng một phân hệ sở hữu, một đợt, các API và quy tắc liên quan. Khi nghiệm thu, cột cuối chỉ tới tiêu chí đã duyệt ở M1; cột đó được điền sau khi khảo sát. Thư viện và kỹ thuật cho từng chức năng ở [báo cáo công nghệ](bao-cao-cong-nghe.md), mục 4.

| Mã | Chức năng | Phân hệ | Đợt | API / sự kiện chính | Quy tắc | Tiêu chí nghiệm thu |
| --- | --- | --- | --- | --- | --- | --- |
| PLT-01 | Đăng nhập & tài khoản | identity | 1 | `/auth/*`, `/users` | – | Chốt ở M1 |
| PLT-02 | Phân quyền theo vai trò | identity | 1 | `/roles`, `/me` | BR-19 | Chốt ở M1 |
| PLT-03 | Thông báo | notification | 2 | `/notifications`, `/driver/push-subscriptions`, `SosEscalated` | BR-29 | Chốt ở M1 |
| PLT-04 | Nhật ký thao tác | audit | 0 | `/audit-log` | BR-30 | Chốt ở M1 |
| PLT-05 | Cài đặt & danh mục lý do | settings | 1 | `/settings`, `/reason-codes` | – | Chốt ở M1 |
| PLT-06 | Đồng ý xử lý dữ liệu vị trí | identity | 1 | `/driver/consents`, `ConsentGranted`, `ConsentWithdrawn` | BR-28 | Chốt ở M1 |
| MDM-01 | Loại xe | masterdata | 1 | `/vehicle-types` | – | Chốt ở M1 |
| MDM-02 | Hồ sơ xe & giấy tờ | fleet | 1 | `/vehicles`, `/compliance-document-types` | BR-07 | Chốt ở M1 |
| MDM-03 | Hồ sơ tài xế | fleet | 1 | `/drivers`, `/drivers/{id}/leaves` | BR-08 | Chốt ở M1 |
| MDM-04 | Khách hàng & bên giao nhận | masterdata | 1 | `/customers` | BR-12 | Chốt ở M1 |
| MDM-05 | Hợp đồng | masterdata | 1 | `/contracts` | BR-23 | Chốt ở M1 |
| MDM-06 | Địa điểm thường dùng | masterdata | 1 | `/locations`, `/geocode` | BR-10 | Chốt ở M1 |
| MDM-07 | Nhà xe thuê ngoài | masterdata | 1 | `/carriers` | – | Chốt ở M1 |
| ORD-01 | Tạo đơn vận chuyển | order | 2 | `/orders` | BR-01, BR-02 | Chốt ở M1 |
| ORD-02 | Tách đơn | order | 2 | `/orders/{id}/split` | BR-03 | Chốt ở M1 |
| ORD-03 | Sửa / huỷ / hẹn lại đơn | order | 2 | `/orders/{id}/cancel`, `/reschedule` | BR-04, BR-05 | Chốt ở M1 |
| ORD-04 | Giao thất bại & hoàn hàng | order | 2 | `/orders/{id}/return`, `/work-items/{id}/resolve-return` (Đ-17) | BR-06 | Chốt ở M1 |
| ORD-06 | Đơn định kỳ (kéo lên, Đ-49) | order | P21 | `/recurring-orders` | BR-31, BR-32 | Chốt sau M1 |
| TRK-04 | Đường dẫn theo dõi cho khách (kéo lên, Đ-47) | notification | P22 | `/tracking-links`, `/t/{code}` | – | Chốt sau M1 |
| PLT-07 | Thông báo cho khách (kéo lên, Đ-47) | notification | P22 | `/outbound-messages`, `/customers/{id}/notification-settings` | – | Chốt sau M1 |
| MDM-09 | Thu hồi vỏ pallet, một phần (kéo lên, Đ-50) | masterdata | P25 | `/customers` | BR-33 | Chốt sau M1 |
| ORD-05 | Tìm kiếm, lọc & xuất Excel | order | 2 | `/orders`, `/orders/export`, `/exports/{id}` | – | Chốt ở M1 |
| DSP-01 | Lập chuyến | dispatch | 3 | `/trips`, `/dispatch`, `/recall`, `/cancel`, `/trips/{id}/waybill.pdf` | BR-22 | Chốt ở M1 |
| DSP-02 | Gán xe & tài xế có kiểm tra ràng buộc | dispatch | 3 | `/eligible-vehicles`, `/eligible-drivers`, `/assign` | BR-07, BR-08, BR-09 | Chốt ở M1 |
| DSP-03 | Màn hình điều phối & việc cần xử lý | dispatch | 3 | `/dispatch-board`, `/work-items`, `/stream` | BR-13, BR-16, BR-29 | Chốt ở M1 |
| DSP-04 | Đổi xe / tài xế | dispatch | 4 | `/trips/{id}/assign`, `/transfer` | BR-26 | Chốt ở M1 |
| DSP-05 | Chuyến xe thuê ngoài | dispatch | 5 | `/trips` (`kind=OUTSOURCED`), `/backfill-events` | BR-18 | Chốt ở M1 |
| DSP-06 | Nhập bù thay tài xế | execution (Đ-24) | 5 | `/trips/{id}/backfill-events` | BR-18 | Chốt ở M1 |
| DRV-01 | Ca làm việc & cài đặt ứng dụng web | execution | 1 | `/driver/bootstrap`, `SHIFT_ENDED`, `LOCATION_SAMPLES` | BR-27, BR-28 | Chốt ở M1 |
| DRV-02 | Danh sách & chi tiết chuyến | execution | 2 | `/driver/trips`, `TRIP_ACCEPTED`, `TRIP_REJECTED` | BR-19, BR-29 | Chốt ở M1 |
| DRV-03 | Dẫn đường | (giao diện) | 3 | Đường dẫn mở Google Maps | – | Chốt ở M1 |
| DRV-04 | Mốc giờ tại điểm | execution | 3 | `STOP_ARRIVED`, `STOP_WORK_STARTED`, `STOP_DEPARTED`, `STOP_SKIPPED` | BR-10, BR-11 | Chốt ở M1 |
| DRV-05 | Bằng chứng lấy & giao hàng | execution | 3 | `TASK_COMPLETED`, `/driver/uploads` | BR-12 | Chốt ở M1 |
| DRV-06 | Ngoại lệ tại điểm | execution | 4 | `TASK_ISSUE_REPORTED`, `TASK_FAILED` | BR-13 | Chốt ở M1 |
| DRV-07 | Số km đầu / cuối chuyến | execution | 4 | `TRIP_STARTED`, `TRIP_COMPLETED`, `TripDistanceMeasured` | BR-14 | Chốt ở M1 |
| DRV-08 | Báo sự cố / SOS | execution | 4 | `INCIDENT_REPORTED`, `SOS_RAISED` | – | Chốt ở M1 |
| DRV-09 | Hoạt động khi mất sóng | execution | 4 | `/driver/events:batch`, `/driver/client-logs` | BR-15, BR-16, BR-17 | Chốt ở M1 |
| TRK-01 | Bản đồ đội xe trực tiếp | tracking | 4 | `/fleet-map`, `/stream` | – | Chốt ở M1 |
| TRK-02 | Kết nối thiết bị giám sát hành trình | tracking | 5 | Việc nền, `/tracking/device-mappings` | – | Chốt ở M2 |
| FLM-01 | Nhắc hạn & chặn giấy tờ hết hạn | fleet | 3 | `/fleet/expiring-documents`, `DocumentExpiring` | BR-21 | Chốt ở M1 |
| DOC-01 | Theo dõi chứng từ gốc | documents | 5 | `/paperwork` | BR-20 | Chốt ở M1 |
| RPT-01 | Bảng kê đối soát theo khách hàng | settlement | 6 | `/settlement/periods/*`, `/export`, `/p/{code}` | BR-22, BR-23 | Mẫu duyệt ở M3 |
| RPT-02 | Chốt kỳ đối soát có phiên bản | settlement | 6 | `/close`, `/reopen-requests`, `/versions` | BR-24, BR-25 | Chốt ở M1 |
| RPT-03 | Báo cáo vận hành cơ bản | reporting | 6 | `/reports/operations`, `/reports/kpis` | – | Chốt ở M1 |

Tổng: 6 chức năng nền tảng, 7 danh mục, 5 đơn hàng, 6 điều phối, 9 ứng dụng tài xế, 2 theo dõi, 1 đội xe, 4 chứng từ và đối soát: 40, khớp mục 6.1 của kế hoạch. Giấy vận tải (Đ-18) không tính là chức năng mới: phần ứng dụng thuộc DRV-02, phần in PDF thuộc DSP-01.
