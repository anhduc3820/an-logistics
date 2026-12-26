# 2. Nghiệp vụ & mô hình miền

Tab này định nghĩa từ vựng chung, các thực thể, vòng đời trạng thái và 33 quy tắc nghiệp vụ của giai đoạn 1. Mỗi quy tắc có mã BR-xx và phải có ít nhất một kiểm thử tự động mang mã đó trong tên.

## Thuật ngữ

Tên tiếng Anh là tên bắt buộc trong mã nguồn, API và cơ sở dữ liệu (bảng dùng dạng số nhiều, snake_case).

| Tiếng Việt | Trong mã | Bảng | Phân hệ | Ghi chú |
| --- | --- | --- | --- | --- |
| Công ty / Chi nhánh | Company / Branch | companies / branches | shared | Mọi bản ghi có `company_id` |
| Khách hàng hợp đồng | Customer | customers | masterdata | Bên thuê vận chuyển, nhận bảng kê |
| Bên gửi / bên nhận | Party | parties | masterdata | Kho, nhà máy, đại lý; thuộc một khách hàng |
| Địa điểm | Location | locations | masterdata | Toạ độ cổng, bán kính xác nhận, giờ nhận hàng |
| Hợp đồng | Contract | contracts | masterdata | Kỳ bảng kê, quy tắc xếp kỳ, mẫu bảng kê |
| Loại xe | VehicleType | vehicle_types | masterdata | Tải trọng, khối lượng toàn bộ, thể tích, pallet, kiểu thùng. Hạng bằng cần có được tính từ bảng quy tắc GPLX, không nhập tay (Đ-14) |
| Nhà xe thuê ngoài | Carrier | carriers | masterdata | Kèm xe và tài xế thường dùng |
| Xe / Rơ-moóc | Vehicle (kind: TRUCK, TRACTOR, TRAILER) | vehicles | fleet | Đầu kéo và rơ-moóc là hai bản ghi |
| Tài xế | Driver | drivers | fleet | Liên kết 1–1 với tài khoản người dùng |
| Giấy tờ | ComplianceDocument | compliance_documents | fleet | Của xe hoặc tài xế, có ngày hết hạn; GPLX cũng là giấy tờ |
| Ngày nghỉ của tài xế | DriverLeave | driver_leaves | fleet | Khoảng ngày; gán trùng thì cảnh báo (Đ-16) |
| Đơn | Order | orders | order | Một yêu cầu vận chuyển |
| Điểm của đơn | OrderPoint (type: PICKUP, DELIVERY) | order_points | order | Một việc lấy hoặc giao tại một địa điểm, có khung giờ |
| Đơn định kỳ | RecurringOrder | recurring_orders | order | Mẫu đơn kèm lịch lặp (Đ-49) |
| Đường dẫn theo dõi | TrackingLink | tracking_links | notification | Trang công khai của một đơn (Đ-47) |
| Tin gửi ra ngoài | OutboundMessage | outbound_messages | notification | Email, Zalo ZNS (ADR-28) |
| Dòng hàng | OrderItem | order_items | order | Tuỳ chọn; không có thì dùng tổng trên đơn |
| Lượt giao | attempt (số thứ tự trên OrderPoint) | order_points.attempt_no | order | Hẹn lại tạo OrderPoint mới cùng đơn |
| Chuyến | Trip | trips | dispatch | Một xe + một tài xế (hoặc xe thuê ngoài) |
| Điểm dừng | Stop | stops | dispatch | Một lần xe dừng tại một địa điểm |
| Việc tại điểm | StopTask | stop_tasks | dispatch | Nối một OrderPoint vào một Stop |
| Việc cần xử lý | WorkItem | work_items | dispatch | Ngoại lệ, sự cố, xung đột đồng bộ, số liệu bất thường |
| Lần sửa số liệu | Correction | corrections | dispatch | Sửa sau hoàn thành (BR-22) |
| Ca làm việc | Shift | shifts | execution | Giới hạn việc ghi vị trí điện thoại |
| Sự kiện tài xế | DriverEvent | driver_events | execution | Chỉ ghi thêm, mã do máy tạo |
| Bằng chứng | Proof (PHOTO, SIGNATURE, DOCUMENT_PHOTO) | proofs | execution | Ảnh trên S3, có giờ và toạ độ |
| Ngoại lệ tại điểm | StopIssue | stop_issues | execution | Thiếu, thừa, hư hỏng, từ chối… |
| Sự cố / SOS | Incident | incidents | execution | Hỏng xe, tai nạn… |
| Dữ kiện phát sinh | BillableFact | billable_facts | execution | Căn cứ tính cước sau này |
| Điểm vị trí | LocationPoint (source: DEVICE, PHONE) | location_points | tracking | Chia phân vùng theo tháng |
| Chứng từ gốc | Paperwork | paperwork | documents | Trạng thái riêng, không trộn với trạng thái đơn |
| Kỳ đối soát | SettlementPeriod | settlement_periods | settlement | Theo khách hàng và hợp đồng |
| Bảng kê / Dòng bảng kê | Statement / StatementLine | statements / statement_lines | settlement | Dòng đã chốt không đổi |
| Nhập bù | backfilled (cờ) | cột trên sự kiện và điểm dừng | execution | Do điều phối nhập thay tài xế |
| Danh mục lý do | ReasonCode | reason_codes | settings | Nhóm: ORDER_EDIT, CANCEL, RESCHEDULE, FAILED, REJECT, ISSUE, SKIP, INCIDENT, BACKFILL, EDIT, REOPEN (mã mặc định ở Đ-12) |
| Đồng ý xử lý dữ liệu | Consent | consents | identity | Theo phiên bản chính sách |
| Nhật ký thao tác | AuditEntry | audit_log | audit | Không ai sửa, xoá được |

## Quan hệ giữa các thực thể chính

Điểm mấu chốt là tách **việc của đơn** (OrderPoint) khỏi **lần xe dừng** (Stop). Nhờ vậy một điểm dừng phục vụ được nhiều đơn, và một đơn đi qua nhiều điểm dừng mà không phải đổi cấu trúc khi sau này có đơn nhiều điểm lấy, ghép hàng hoặc bàn giao giữa hai xe.

- **Order 1–n OrderPoint.** Mỗi đơn có ít nhất một điểm lấy và một điểm giao, theo thứ tự `seq`. Mỗi điểm trỏ tới một Location (hoặc địa chỉ nhập tay kèm toạ độ) và có khung giờ riêng.
- **Order 0–n OrderItem.** Dòng hàng tuỳ chọn. Không có dòng hàng thì đơn mang tổng kg, m³, số kiện. Khi giao một phần, số lượng thực giao ghi trên StopIssue theo dòng hàng (nếu có).
- **Order 0–1 Order cha.** Đơn con có `parent_order_id`, cùng khách hàng và mã tham chiếu. Đơn đã tách không được gán vào chuyến; chỉ đơn con được gán.
- **Trip 1–n Stop 1–n StopTask n–1 OrderPoint.** Chuyến có các điểm dừng theo `seq`. Mỗi việc tại điểm dừng là một OrderPoint được xử lý ở đó. Một OrderPoint có tối đa một StopTask đang hiệu lực (ràng buộc duy nhất có điều kiện trong cơ sở dữ liệu).
- **Trip – Vehicle, Driver hoặc Carrier.** Chuyến xe công ty có `vehicle_id`, `trailer_id` (tuỳ chọn), `driver_id`. Chuyến xe thuê ngoài có `carrier_id` kèm biển số, tên và số điện thoại tài xế dạng chữ, không cần tài khoản.
- **Trip 0–1 Trip gốc.** Khi xe hỏng giữa đường, chuyến mới có `transferred_from_trip_id`; các StopTask chưa làm chuyển sang chuyến mới, StopTask cũ chuyển trạng thái `TRANSFERRED`.
- **Driver 1–n Shift; Shift 1–n Trip.** Ca mở khi tài xế bắt đầu chuyến đầu tiên; chuyến nhiều ngày có thể thuộc nhiều ca (bảng nối `shift_trips`).
- **DriverEvent** luôn gắn `driver_id`, `device_id`, `trip_id`; có thêm `stop_id`, `stop_task_id` khi sự kiện thuộc về điểm. Proof, StopIssue, Incident đều sinh ra từ một DriverEvent và giữ `event_id` đó.

**Ví dụ:** hai đơn A và B cùng lấy ở Kho Long Hậu, giao hai đại lý khác nhau. Điều phối lập một chuyến có 3 điểm dừng: điểm 1 (Kho Long Hậu) có 2 việc là lấy A và lấy B; điểm 2 là giao A; điểm 3 là giao B. Tài xế bấm “đến cổng” một lần cho điểm 1, nhưng bằng chứng và ngoại lệ ghi theo từng việc.

## Vòng đời trạng thái

Trạng thái được theo dõi ở ba cấp: chuyến, điểm dừng (kèm việc tại điểm) và đơn. Trạng thái đơn không được ai đặt tay; nó luôn được tính lại từ các việc tại điểm của đơn. Mọi chuyển trạng thái đi qua một máy trạng thái trong `domain/`; chuyển không hợp lệ trả lỗi `409 INVALID_STATE_TRANSITION`.

### Chuyến (`trips.status`)

*Vòng đời chuyến · 7 trạng thái. Chuyến đi một chiều; từ chối đưa về Nháp, huỷ muộn vẫn giữ dữ liệu.*

```mermaid
stateDiagram-v2
  DRAFT: Nháp (đang lập chuyến)
  DISPATCHED: Đã gửi (chờ tài xế nhận)
  ACCEPTED: Đã nhận (tài xế đã nhận)
  IN_PROGRESS: Đang chạy (đã nhập km đầu)
  TRANSFERRED: Chuyển xe (xe hỏng giữa đường)
  COMPLETED: Hoàn thành (đã nhập km cuối)
  CANCELLED: Đã huỷ (huỷ hoặc huỷ muộn)
  [*] --> DRAFT
  DRAFT --> DISPATCHED
  DISPATCHED --> DRAFT: từ chối hoặc thu hồi
  DISPATCHED --> ACCEPTED
  DISPATCHED --> IN_PROGRESS: tài xế chạy khi chưa bấm nhận (gắn cờ sai thứ tự)
  ACCEPTED --> IN_PROGRESS
  DRAFT --> IN_PROGRESS: chuyến xe thuê ngoài
  IN_PROGRESS --> COMPLETED
  IN_PROGRESS --> TRANSFERRED
  TRANSFERRED --> COMPLETED: tài xế kết thúc phần đã làm
  DRAFT --> CANCELLED
  DISPATCHED --> CANCELLED
  ACCEPTED --> CANCELLED
  IN_PROGRESS --> CANCELLED: huỷ khi xe đã xuất phát = huỷ muộn
  COMPLETED --> [*]
  CANCELLED --> [*]
```

Mã trạng thái: `DRAFT`, `DISPATCHED`, `ACCEPTED`, `IN_PROGRESS`, `TRANSFERRED`, `COMPLETED`, `CANCELLED` (kèm cờ `late_cancel`). Chuyến xe thuê ngoài bỏ qua `DISPATCHED` và `ACCEPTED`: điều phối chuyển thẳng từ `DRAFT` sang `IN_PROGRESS` khi xe xuất phát.

`TRANSFERRED` là trạng thái trung gian, không phải trạng thái cuối (Đ-04): chuyến đang `TRANSFERRED` không huỷ được, và chuyển sang `COMPLETED` khi tài xế nhập km cuối cho phần đã chạy. `TripCompleted` của chuyến cũ vẫn được phát để tính dữ kiện phát sinh cho phần đã chạy.

### Điểm dừng (`stops.status`) và việc tại điểm (`stop_tasks.status`)

| Trạng thái điểm dừng | Mã | Vào khi | Ra khi |
| --- | --- | --- | --- |
| Chờ | `PENDING` | Chuyến được lập | Tài xế chọn điểm này là điểm kế tiếp |
| Đang đến | `EN_ROUTE` | Điểm trước đã rời đi hoặc chuyến bắt đầu | Sự kiện `ARRIVED` |
| Đã đến | `ARRIVED` | Sự kiện `ARRIVED` (so với vùng địa lý, BR-10) | Sự kiện `WORK_STARTED` |
| Đang bốc/dỡ | `IN_SERVICE` | Sự kiện `WORK_STARTED` | Mọi việc tại điểm đã kết thúc |
| Hoàn thành | `DONE` | Mọi việc `DONE` | Sự kiện `DEPARTED` ghi giờ rời đi |
| Hoàn thành có ngoại lệ | `DONE_WITH_ISSUES` | Ít nhất một việc `DONE_WITH_ISSUES` hoặc `FAILED`, còn lại xong | – |
| Thất bại | `FAILED` | Mọi việc `FAILED` | – |
| Tạm bỏ qua | `SKIPPED` | Tài xế bỏ qua, có lý do | Tài xế quay lại: nhận `STOP_ARRIVED` cho điểm này thì sang `ARRIVED` (Đ-29). Chuyến kết thúc khi điểm còn bị bỏ qua thì điểm giữ `SKIPPED`, việc chưa làm của điểm sang `CANCELLED` và đơn về danh sách chờ điều phối, kể cả khi hàng đã lên xe; mỗi đơn một việc cần xử lý, không tính là một lần giao thất bại (Đ-60) |
| Đã huỷ | `CANCELLED` | Điều phối huỷ điểm | – |
| Đã chuyển xe | `TRANSFERRED` | Mọi việc của điểm đã chuyển sang chuyến khác (Đ-04) | – |

Trạng thái điểm được tính từ các việc của điểm, bỏ qua việc `TRANSFERRED`. Ví dụ: một việc `DONE` và một việc `TRANSFERRED` thì điểm là `DONE`.

Việc tại điểm có các trạng thái `PENDING`, `DONE`, `DONE_WITH_ISSUES`, `FAILED`, `CANCELLED`, `TRANSFERRED`. Giờ rời đi (`DEPARTED`) chỉ là mốc giờ, không phải trạng thái. Điểm dừng và việc có cờ `backfilled` khi do điều phối nhập thay.

### Đơn (`orders.status`, tính tự động)

Xét các việc tại điểm còn hiệu lực của đơn, theo thứ tự từ trên xuống; dòng đầu tiên khớp là kết quả. `order` không đọc `dispatch`: nó giữ bản chép tình trạng từng điểm (`order_points.status`: `UNPLANNED`, `PLANNED`, `IN_PROGRESS`, `DONE`, `DONE_WITH_ISSUES`, `FAILED`, `CANCELLED`) cập nhật từ sự kiện `StopTaskChanged` (Đ-29).

| Điều kiện | Trạng thái | Mã |
| --- | --- | --- |
| Đơn bị huỷ | Đã huỷ | `CANCELLED` |
| Chưa có việc nào thuộc chuyến | Chờ điều phối | `UNASSIGNED` |
| Chưa lấy được hàng ở điểm nào, có điểm lấy `FAILED` chưa hẹn lại, còn việc giao chưa kết thúc (Đ-63) | Đang lấy hàng | `PICKING_UP` |
| Có điểm giao mới do hẹn lại, chưa thuộc chuyến | Hẹn lại | `RESCHEDULED` |
| Chuyến chưa chạy | Đã gán | `ASSIGNED` |
| Còn việc lấy chưa kết thúc | Đang lấy hàng | `PICKING_UP` |
| Đã lấy xong, còn việc giao chưa kết thúc, chưa giao xong việc nào | Đang vận chuyển | `IN_TRANSIT` |
| Đã giao xong ít nhất một việc, còn việc giao chưa kết thúc | Hoàn thành một phần | `PARTIALLY_DONE` |
| Mọi việc giao `FAILED` | Thất bại | `FAILED` |
| Mọi việc kết thúc, có ít nhất một ngoại lệ, hoặc có điểm lấy thất bại mà lượt hẹn lại đã bị huỷ (Đ-63) | Hoàn thành có ngoại lệ | `DONE_WITH_ISSUES` |
| Mọi việc `DONE` | Hoàn thành | `DONE` |

Đơn cha đã tách: `DONE` khi mọi đơn con `DONE`; có đơn con `FAILED` hoặc `DONE_WITH_ISSUES` thì là `DONE_WITH_ISSUES`; còn lại là `PARTIALLY_DONE`. Khi chưa đơn con nào chạy (mọi đơn con còn `UNASSIGNED`, `RESCHEDULED` hoặc `ASSIGNED`) thì đơn cha giữ nguyên trạng thái; đơn con đã huỷ không tính (Đ-35). Trạng thái chứng từ gốc theo dõi riêng ở bảng `paperwork` (BR-20).

**Sửa đơn (Đ-35).** Điểm và dòng hàng chỉ đổi được khi đơn ở `UNASSIGNED`. Đơn ở trạng thái khác chỉ sửa được thông tin chung; gửi điểm hoặc dòng hàng khác bản hiện tại thì từ chối (`INVALID_STATE_TRANSITION`). Sửa không xoá dòng: điểm bị gỡ chuyển `CANCELLED`, dòng hàng bị gỡ ghi `archived_at`; cả hai không còn hiện trong đơn.

## Quy tắc nghiệp vụ

“Chặn” nghĩa là API từ chối với mã lỗi nêu trong ngoặc (tab 4). “Cờ” nghĩa là vẫn lưu nhưng đánh dấu để hiện trên bảng kê, báo cáo hoặc tạo việc cần xử lý. Giá trị trong ngoặc vuông là tham số cài đặt (PLT-05) kèm mặc định.

| Mã | Quy tắc | Khi vi phạm | Chức năng |
| --- | --- | --- | --- |
| BR-01 | Mỗi đơn có đúng một khách hàng hợp đồng; hợp đồng không bắt buộc. Bên gửi/nhận phải thuộc khách hàng đó hoặc là địa chỉ nhập tay. Khách đã lưu trữ không nhận đơn mới; đơn đang có vẫn chạy tiếp (Đ-77) | Chặn (`VALIDATION_FAILED`) | ORD-01 |
| BR-02 | Đơn có ít nhất 1 điểm lấy và 1 điểm giao; điểm lấy đứng trước điểm giao cùng hàng; khung giờ `from < to` | Chặn (`VALIDATION_FAILED`) | ORD-01 |
| BR-03 | Tách đơn: đơn con kế thừa khách hàng, mã tham chiếu, điểm; tổng kg, m³, số kiện của các đơn con không vượt đơn cha. Đơn cha đã tách không gán vào chuyến | Chặn (`SPLIT_EXCEEDS_PARENT`) | ORD-02 |
| BR-04 | Sửa hoặc huỷ đơn bắt buộc chọn lý do. Huỷ khi chuyến đã `IN_PROGRESS` hoặc xe đã đến điểm lấy là huỷ muộn: giữ chuyến, giữ dữ kiện phát sinh. Tài xế được báo ngay | Chặn nếu thiếu lý do | ORD-03 |
| BR-05 | Hẹn lại tạo OrderPoint mới cùng đơn với `attempt_no + 1`; việc cũ là `FAILED` với `failure_party = CUSTOMER`, không tính là giao thất bại do công ty. Điểm đang trong chuyến (`PLANNED`, `IN_PROGRESS`) không hẹn lại được: thu hồi hoặc bỏ điểm khỏi chuyến trước, chuyến đang chạy thì chờ điểm được ghi `FAILED` (Đ-37). Hẹn lại được cả điểm lấy `FAILED`, khi đơn còn việc giao chưa kết thúc. Việc giao cuối kết thúc mà điểm lấy hẹn lại chưa xong thì điểm đó bị huỷ nếu chưa chuyến nào chạy tới, và có một việc cần xử lý: phần hàng còn lại đi đơn mới, hoặc đi cùng lượt giao lại nếu việc giao thất bại (Đ-63) | Chặn (`INVALID_STATE_TRANSITION`) | ORD-03 |
| BR-06 | Giao thất bại ghi lý do và ảnh; điều phối chọn tạo đơn trả hàng (liên kết `return_of_order_id`) hoặc lượt giao lại. Hàng còn trên xe (giao thất bại, từ chối một phần, huỷ muộn sau khi đã lấy hàng) xử lý theo một trong ba cách: gắn đơn trả vào chuyến đang chạy (việc lấy `DONE` ngay, số lượng = phần chênh), giao lại, hoặc tạo đơn trả thủ công; tham số [dispatch.return_auto_attach = false] (Đ-17). Huỷ chuyến khi còn hàng trên xe thì cảnh báo `CARGO_ON_BOARD` và khuyên chuyển chuyến; vẫn huỷ thì mỗi đơn đã lên hàng có một việc cần xử lý và về danh sách chờ (Đ-60, điều phối chưa xác nhận). Đơn huỷ muộn còn hàng luôn có việc cần xử lý, mỗi xe còn hàng đúng một việc, kể cả khi đã giao một phần, đã chuyển chuyến hoặc chuyến đã kết thúc. Đã giao hoặc đã trả một phần, đơn đã có đơn trả tạo bằng tay, hàng ở nhiều xe, hoặc đơn nhiều điểm lấy còn điểm chưa lấy được hàng, thì số lượng là không biết, chỉ tạo đơn trả thủ công (Đ-63) | Chặn nếu thiếu lý do hoặc ảnh | ORD-04 |
| BR-07 | Gán xe chỉ cho phép khi: tải trọng và thể tích đủ cho tải lớn nhất tích luỹ theo thứ tự điểm (cả đơn lên ở điểm lấy đầu, xuống sau điểm giao cuối, Đ-38); kiểu thùng đúng yêu cầu đơn; giấy tờ bắt buộc của xe có đủ và còn hạn mọi ngày của chuyến (Đ-38); xe không ở trạng thái bảo dưỡng hoặc tạm ngưng | Chặn (`VEHICLE_NOT_ELIGIBLE`, kèm danh sách lý do) | DSP-02 |
| BR-08 | Gán tài xế chỉ cho phép khi: GPLX còn hạn mọi ngày của chuyến; một hạng trên GPLX có quy tắc khớp với xe trong bảng `license_class_rules` (khớp loại xe; khớp khối lượng theo đúng cơ sở của quy tắc: khối lượng toàn bộ với bằng luật 2024, trọng tải với bằng cũ; cho phép kéo rơ-moóc nếu chuyến có rơ-moóc); tài xế không tạm ngưng. Xe thiếu số liệu khối lượng thì chặn (Đ-14). Tạm ngưng, lưu trữ hoặc khoá tài khoản tài xế có hiệu lực ngay; mỗi chuyến còn mở của tài xế đó có một việc `DRIVER_UNAVAILABLE` (Đ-74) | Chặn (`DRIVER_NOT_ELIGIBLE`; `MISSING_VEHICLE_WEIGHT`) | DSP-02, MDM-03 |
| BR-09 | Cảnh báo (không chặn) khi: xe hoặc tài xế trùng thời gian với chuyến khác (`SCHEDULE_OVERLAP`); ghép đơn của khách có cờ “không ghép chung” (`NO_SHARE_CUSTOMER`); số khách khác nhau trên chuyến vượt [dispatch.max_customers_per_trip = 2] (`MAX_CUSTOMERS_PER_TRIP`, Đ-48); số pallet tích luỹ vượt sức chứa pallet của loại xe, chỉ xét khi cả hai cùng có số liệu (`OVER_PALLET_CAPACITY`, Đ-06); ngày của chuyến trùng ngày nghỉ của tài xế (`DRIVER_ON_LEAVE`, Đ-16). Xét khi gán, khi sửa và khi gửi chuyến; khi sửa và khi gửi chỉ hỏi mã chưa ai xác nhận (Đ-64). Điều phối xác nhận thì lưu lại lần xác nhận ở `trip_assignments` | Cảnh báo, lưu xác nhận | DSP-02 |
| BR-10 | Mốc `ARRIVED` so với vùng địa lý: bán kính riêng của địa điểm, nếu không có thì [geofence.default_radius_m = 200]. Ngoài vùng hoặc không có toạ độ thì vẫn ghi | Cờ `geofence_mismatch` | DRV-04 |
| BR-11 | Mốc tại điểm theo thứ tự `ARRIVED → WORK_STARTED → (hoàn thành việc) → DEPARTED`. Tài xế được đổi thứ tự điểm hoặc bỏ qua điểm kèm lý do | Chặn trên ứng dụng; máy chủ nhận sự kiện sai thứ tự thì ghi và gắn cờ | DRV-04 |
| BR-12 | Hoàn thành một việc giao cần đủ bằng chứng theo yêu cầu của khách: số ảnh tối thiểu, chữ ký, ảnh biên bản, tên người nhận thực tế. Yêu cầu được chép từ khách vào từng việc tại điểm lúc gửi chuyến, nên khách đổi yêu cầu sau đó thì chuyến đã gửi vẫn theo yêu cầu cũ (Đ-24). Ảnh phải chụp từ camera trong ứng dụng | Chặn (`PROOF_REQUIRED`) | DRV-05 |
| BR-13 | Ngoại lệ tại điểm ghi loại, lý do, ảnh, số lượng (theo dòng hàng nếu có). Loại hợp lệ theo loại điểm: lấy `NOT_READY`, `SHORT`, `OVER`, `WRONG_GOODS`; giao `SHORT`, `OVER`, `DAMAGED`, `PARTIAL_REJECT` (Đ-12). Mỗi ngoại lệ tạo một việc cần xử lý, chưa gán người phụ trách, điều phối tự nhận (Đ-41). `NOT_READY` là lấy hàng thất bại do khách hàng (`FAILED`, `failure_party = CUSTOMER`), hẹn lấy lại được (BR-05); chuyến đi không được ghi lại trên dòng bảng kê, có tính phí hay không thì còn chờ khách (Đ-60, Đ-63; khách chưa xác nhận) | Tạo WorkItem `STOP_ISSUE` | DRV-06, DSP-03 |
| BR-14 | Bắt đầu chuyến cần số km đầu và ảnh đồng hồ; kết thúc chuyến cần km cuối ≥ km đầu và ảnh. Chênh lệch so với quãng đường từ thiết bị (do `tracking` đo và gửi qua `TripDistanceMeasured`, Đ-24) vượt [odometer.deviation_pct = 15] thì gắn cờ. Đồng hồ hỏng: dùng km thiết bị | Chặn nếu thiếu; cờ `odometer_anomaly` | DRV-07 |
| BR-15 | Mỗi sự kiện tài xế có `event_id` (UUIDv7) do máy tạo. Gửi lại cùng `event_id` trả kết quả cũ, không ghi lần hai | Idempotent | DRV-09 |
| BR-16 | Sự kiện tài xế không bao giờ bị sửa hoặc xoá. Sự kiện đến cho điểm đã bị điều phối huỷ hoặc đổi: giữ kết quả của tài xế, để điều phối quyết định | Tạo WorkItem `SYNC_CONFLICT` | DRV-09, DSP-03 |
| BR-17 | Giờ trên máy lệch giờ máy chủ quá [sync.clock_skew_min = 10] phút | Cờ `clock_skew`, WorkItem `DATA_ANOMALY` | DRV-09 |
| BR-18 | Nhập bù chỉ do điều phối, bắt buộc lý do và ít nhất 1 ảnh chứng từ. Dữ liệu nhập bù đi qua cùng luồng sự kiện với tài xế, `source = BACKFILL` | Chặn nếu thiếu; cờ `backfilled` | DSP-06 |
| BR-19 | Tài xế chỉ đọc được chuyến đang giao cho mình (từ `DISPATCHED`) và các chuyến đã hoàn thành trong [driver.history_days = 7] ngày; chỉ đọc xe gắn với các chuyến đó | 404 (không tiết lộ tồn tại) | PLT-02 |
| BR-20 | Chứng từ gốc đi theo trạng thái `NOT_COLLECTED → COLLECTED_BY_DRIVER → RECEIVED_BY_OFFICE → RETURNED_TO_CUSTOMER`; bước cuối chỉ khi khách yêu cầu trả. Khách không yêu cầu chứng từ gốc thì đơn mang `NOT_REQUIRED` | Chặn chuyển bỏ bước | DOC-01 |
| BR-21 | Giấy tờ xe và GPLX được nhắc trước [fleet.reminder_days = 30,15,7] ngày; hết hạn thì không gán được (BR-07, BR-08). Người nhận nhắc là người có `trip.dispatch`, GPLX gửi thêm chính tài xế (Đ-38) | Thông báo; chặn khi gán | FLM-01 |
| BR-22 | Sau khi chuyến hoàn thành, điều phối được sửa số liệu khi kỳ chưa chốt, bắt buộc lý do. Km hoặc thời gian chờ đổi quá [edit.approval_threshold_pct = 10] so với giá trị gốc, hoặc so với giá trị được duyệt gần nhất, thì chờ Kế toán xác nhận mới có hiệu lực; các lần sửa nhỏ được cộng dồn. Giờ sửa làm đổi ngày nghiệp vụ thì luôn chờ duyệt (Đ-69; kế toán chưa xác nhận, Đ-60). Người duyệt phải khác người đề nghị sửa (Đ-15). | Dòng mang cờ `edited`; trạng thái `PENDING_APPROVAL`; tự duyệt bị chặn (`FORBIDDEN`) | DSP-01, RPT-01 |
| BR-23 | Xếp đơn vào kỳ theo quy tắc hợp đồng; mặc định theo ngày nghiệp vụ (giờ Việt Nam, cắt ngày lúc [business_day.cutoff_time = 04:00], Đ-48) hoàn thành điểm giao cuối. Kỳ đó đã chốt thì vào kỳ kế tiếp, không mở lại kỳ cũ. **Chưa hiện thực (Đ-60, ENG-407, ENG-408; kế toán chưa xác nhận):** giao lại sau khi kỳ đầu đã chốt thì thành dòng bổ sung ở kỳ kế tiếp, kỳ đã chốt giữ nguyên | Cờ `late_entry` | RPT-01 |
| BR-24 | Chốt kỳ sao chép toàn bộ dòng thành phiên bản N bất biến. Sau khi chốt, mọi thay đổi đơn, chuyến, dữ kiện thuộc kỳ bị chặn. Thay đổi vẫn tới sau khi chốt (giao lại xong, lần sửa được duyệt đúng lúc chốt, sự kiện tới muộn) không sửa dòng của kỳ mà thành một sai lệch; Kế toán đề nghị mở lại kỳ hoặc bỏ qua kèm ghi chú (Đ-68). Trước khi chốt, hệ thống liệt kê việc còn dở của kỳ: chỉ sự kiện chưa xử lý xong mới chặn chốt; mỗi loại còn lại Kế toán phải xác nhận riêng, có ghi nhật ký (Đ-71; kế toán chưa xác nhận quy tắc này, Đ-60) | Chặn (`PERIOD_CLOSED`, `PERIOD_NOT_READY`, `WARNINGS_NOT_ACKNOWLEDGED`) | RPT-02 |
| BR-25 | Mở lại kỳ: Kế toán đề nghị kèm lý do, Ban giám đốc duyệt. Người đề nghị không tự duyệt được. Chốt lại tạo phiên bản N+1, phiên bản cũ giữ nguyên | Chặn (`FORBIDDEN`) | RPT-02 |
| BR-26 | Xe hỏng giữa đường: các việc chưa làm chuyển sang chuyến mới (`DRAFT`, liên kết chuyến gốc), chuyến cũ sang `TRANSFERRED`; khi tài xế kết thúc phần đã làm thì chuyến cũ sang `COMPLETED` (Đ-04) | – | DSP-04 |
| BR-27 | Ca tự mở khi tài xế bắt đầu chuyến đầu tiên, nhắc đóng khi hết chuyến, tự đóng sau [shift.auto_close_idle_h = 2] giờ không có thao tác và không còn chuyến đang chạy. Giờ kết thúc là lúc tài xế bấm đóng trên máy; ca tự đóng thì là lần hoạt động cuối được ghi nhận (Đ-73) | Tự đóng ca | DRV-01 |
| BR-28 | Vị trí điện thoại chỉ được ghi khi tài xế đang trong ca và có đồng ý còn hiệu lực. SOS ngoài ca vẫn được nhận, nhưng không kèm vị trí (Đ-60). Rút đồng ý thì ngừng ghi từ thời điểm đó; ứng dụng vẫn dùng được, sự kiện không có toạ độ. `execution` và `tracking` biết trạng thái đồng ý qua sự kiện `ConsentGranted`/`ConsentWithdrawn` (Đ-24) | Máy chủ bỏ toạ độ nếu không hợp lệ | PLT-06, DRV-01 |
| BR-29 | Chuyến đã gửi mà tài xế chưa mở xem sau [dispatch.unseen_alert_min = 15] phút thì báo điều phối, mỗi lần gửi một việc (Đ-38). Tài xế từ chối phải có lý do; chuyến về `DRAFT`, bỏ gán tài xế. Báo thêm khi chuyến chưa được nhận [dispatch.not_accepted_alert_min = 60] phút trước giờ đi dự kiến, chưa chạy [dispatch.not_started_alert_min = 15] phút sau giờ đi dự kiến, hoặc khung giờ của điểm còn chưa tới [dispatch.late_alert_min = 30] phút mà chưa ghi nhận xe đến; việc tự đóng khi hết lý do (Đ-74; điều phối chưa xác nhận các mức này) | WorkItem `TRIP_UNSEEN`, `TRIP_NOT_ACCEPTED`, `TRIP_NOT_STARTED`, `STOP_LATE` | DSP-03, DRV-02 |
| BR-30 | Mọi thay đổi dữ liệu nghiệp vụ ghi nhật ký: ai, khi nào, đối tượng, giá trị trước và sau, lý do. Nhật ký không sửa, không xoá được, kể cả quản trị | Quyền cơ sở dữ liệu chặn UPDATE/DELETE | PLT-04 |
| BR-31 | Một mẫu đơn định kỳ sinh tối đa một đơn cho một ngày lấy hàng (Đ-49) | Ràng buộc duy nhất; chạy lại không sinh thêm | ORD-06 |
| BR-32 | Mẫu tạm dừng, lưu trữ, ngoài hiệu lực, hợp đồng hết hạn, khách đã lưu trữ (Đ-77) hoặc ngày bỏ qua thì không sinh; đơn sinh ra qua cùng kiểm tra BR-01, BR-02 (Đ-49) | Không sinh; lỗi kiểm tra thì ghi vào lần chạy và báo điều phối | ORD-06 |
| BR-33 | Việc giao của khách bật thu hồi vỏ pallet (chép vào việc lúc gửi chuyến) phải có số pallet giao và số vỏ thu về ≥ 0 (Đ-50) | Chặn (`PROOF_REQUIRED`) | MDM-09 |

Quy tắc về quy trình không do phần mềm kiểm tra (ví dụ “hệ thống là kênh giao việc duy nhất”) được theo dõi bằng chỉ số ở mục dưới, không có mã BR.

## Dữ kiện phát sinh

Giai đoạn 1 không tính tiền, nhưng phải ghi đủ các dữ kiện dưới đây để phân hệ cước sau này không phải thu thập lại. Dữ kiện được tính khi chuyến hoàn thành (sự kiện `TripCompleted`, rồi `TripDistanceMeasured` từ `tracking` cho phần quãng đường), lưu vào `billable_facts`, và tính lại nếu điều phối sửa số liệu khi kỳ chưa chốt (`CorrectionApplied`). Mỗi lần tính xong, `execution` phát `BillableFactsRecorded` kèm `revision` để `settlement` cập nhật dòng bảng kê (Đ-08, Đ-24).

| Dữ kiện | Cấp | Cách tính | Thiếu dữ liệu thì |
| --- | --- | --- | --- |
| Tổng km | Chuyến | km cuối − km đầu. Là km của cả chuyến: bảng kê ghi "Km chuyến (chung)" kèm số đơn trên chuyến, không cộng qua các đơn (Đ-70) | Dùng km từ thiết bị, gắn cờ |
| Km có hàng / km rỗng | Chuyến | Quãng đường từ thiết bị giữa `DEPARTED` điểm trước và `ARRIVED` điểm sau; đoạn có tải tích luỹ > 0 là có hàng | Để trống, cờ `distance_unavailable` |
| Số điểm dừng | Chuyến, đơn | Đếm điểm không bị huỷ và không chuyển xe (`CANCELLED`, `TRANSFERRED` không tính) | – |
| Thời gian chờ | Điểm dừng | `WORK_STARTED` − `ARRIVED` (phút) | Để trống nếu thiếu mốc |
| Thời gian bốc/dỡ | Điểm dừng | Việc cuối cùng xong − `WORK_STARTED` | Để trống |
| Người bốc xếp | Điểm dừng | Tài xế chọn: tài xế, kho, thuê ngoài | Nhập bù và thuê ngoài bắt buộc chọn (Đ-48): thiếu thì máy chủ từ chối cả lần nhập bù (`HANDLED_BY_REQUIRED`). Dữ liệu cũ không có thì không ghi dữ kiện; điểm có hàng được bốc dỡ mang cờ `handled_by_missing`, bảng kê ghi "Không ghi nhận" (Đ-70) |
| Qua đêm | Chuyến | Số lần chuyến đang chạy qua giờ cắt ngày [business_day.cutoff_time], giờ Việt Nam (Đ-48) | – |
| Giao lại | Đơn | Số điểm giao có `attempt_no > 1`, tách theo bên gây ra (khách / công ty) | – |
| Huỷ muộn | Đơn, chuyến | Cờ `late_cancel` kèm km đã chạy | – |
| Hàng hoàn | Đơn | Có đơn trả hàng liên kết | – |
| Khối lượng | Đơn | kg, m³, số kiện, số pallet thực giao | Lấy theo đơn |
| Loại xe thực dùng | Chuyến | Loại xe của xe đã chạy (có thể khác loại xe khách yêu cầu) | – |

## Chỉ số vận hành

Các phần gắn Đ-48…Đ-50 ở tab này đã có mã. Các chỉ số này hiện trên báo cáo RPT-03, tính theo ngày, xe, tài xế, khách hàng. Công thức dưới đây đã được chủ dự án chốt để hiện thực (Đ-44, gồm cách tính ngày và các chỗ làm rõ); đổi công thức thì sửa view trong schema `reporting`. Mọi chỉ số loại trừ chuyến và đơn đã huỷ (trừ khi ghi rõ).

| Chỉ số | Công thức | Mục tiêu tháng đầu |
| --- | --- | --- |
| Chuyến trên hệ thống | Số chuyến `COMPLETED` (gồm xe thuê ngoài) ÷ số chuyến thực tế do khách đối chiếu | ≥ 95% |
| Bằng chứng đúng yêu cầu | Việc giao `DONE` có đủ bằng chứng ÷ tổng việc giao `DONE` | ≥ [kpi.target_evidence_pct = 98]% |
| Km hợp lệ | Chuyến có km đầu, km cuối, ảnh và không có cờ `odometer_anomaly` ÷ chuyến hoàn thành | ≥ [kpi.target_km_valid_pct = 95]% |
| Tỷ lệ nhập bù | Chuyến có ít nhất một điểm `backfilled` ÷ chuyến xe công ty hoàn thành | ≤ [kpi.target_backfill_max_pct = 5]% |
| Đúng khung giờ | Điểm có `ARRIVED` trong khung giờ ± [kpi.on_time_tolerance_min = 15] ÷ điểm có khung giờ | Lấy mốc tháng đầu |
| Giao thành công lần đầu | Đơn `DONE` chỉ có `attempt_no = 1` ÷ đơn kết thúc; hẹn lại do khách tách riêng | Lấy mốc |
| Thời gian chờ, bốc/dỡ | Trung vị và phân vị 90 theo khách hàng và địa điểm | Lấy mốc |
| Thời gian điều phối | Thời điểm chuyến `DISPATCHED` − thời điểm tạo đơn (trung vị) | Lấy mốc lần gửi đầu tiên; xe thuê ngoài lấy lúc xuất phát (Đ-44) |
| Tỷ lệ ngoại lệ | Chuyến có StopIssue, Incident hoặc cờ bất thường ÷ chuyến hoàn thành; chia theo loại và lý do | Lấy mốc |
| Chứng từ gốc đúng hạn | Đơn `RECEIVED_BY_OFFICE` trong [paperwork.on_time_days = 1] ngày từ khi giao xong (Đ-48) ÷ đơn cần chứng từ gốc | Lấy mốc |
| Sử dụng xe | Số ngày xe có chuyến ÷ số ngày trong kỳ; km rỗng ÷ tổng km | Lấy mốc |
| Độ tin cậy dữ liệu | Phút có vị trí thiết bị trong lúc chuyến chạy ÷ tổng phút chạy; sự kiện đồng bộ trong 2 phút ÷ tổng sự kiện | ≥ [kpi.target_device_position_pct = 90]% vị trí |
