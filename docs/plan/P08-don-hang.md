# P08 · Đơn hàng

> Đợt 2 · Chức năng: ORD-01…ORD-05 · BR-01…BR-06 · Cần xong trước: P05, P06 · Nhánh gợi ý: `feat/ORD-0x-*`

## Mục tiêu

Điều phối tạo, tách, sửa, huỷ, hẹn lại đơn, tạo đơn trả hàng, tìm kiếm và xuất Excel. Trạng thái đơn được tính tự động từ bản chép tình trạng từng điểm, không ai đặt tay. Kèm mẫu bảng kê dựng từ dữ liệu thử để Kế toán duyệt ở M3.

## Đọc trước (bắt buộc)

- `docs/02-nghiep-vu.md` § Quan hệ giữa các thực thể chính, § Đơn (`orders.status`, tính tự động), BR-01…BR-06
- `docs/03-co-so-du-lieu.md` § Đơn hàng (`ordering`), § Chỉ mục cần có ngay từ đầu (đơn, `pg_trgm`)
- `docs/04-api-su-kien.md` § Đơn hàng và điều phối (dòng `/orders…`, `/exports/{id}`), § Sự kiện nghiệp vụ (`OrderCreated`, `OrderUpdated`, `OrderSplit`, `OrderCancelled`, `OrderStatusChanged`, `OrderCompleted`, `StopTaskChanged`)
- `docs/dinh-chinh-dac-ta.md` Đ-07 (dữ liệu `OrderCompleted` mang cho `settlement`), Đ-12 (nhóm lý do `ORDER_EDIT`, `CANCEL`, `RESCHEDULE`, `FAILED`), Đ-17 (đọc để biết phần nào làm ở P13), Đ-24 (chép yêu cầu chứng từ vào đơn), Đ-26 (`/exports/{id}`), Đ-29 (`StopTaskChanged`, `order_points.status`)
- `docs/bao-cao-cong-nghe.md` § 4.3 (ORD-01…05)

## Task

### P08-T01 · ORD-01 tạo đơn

- Migration `ordering.orders`, `order_points`, `order_items` đúng DDL tab 3; chỉ mục theo § Chỉ mục.
- Aggregate `Order` + `OrderPoint` + `OrderItem` trong `order/domain`; BR-01 (một khách; bên gửi/nhận thuộc khách đó hoặc địa chỉ nhập tay; hợp đồng tuỳ chọn) và BR-02 (≥ 1 lấy, ≥ 1 giao, lấy trước giao, `window_from < window_to`) → 422 `VALIDATION_FAILED`.
- Use case tạo đơn: `Idempotency-Key`, mã `DH-yymm-nnnnn`, kiểm khách/bên/địa điểm qua `MasterdataApi`, chép `paperwork_required`, `paperwork_return_required` từ khách (Đ-24), phát `OrderCreated`, ghi nhật ký.
- `GET /orders/{id}`, `POST /orders`, `PUT /orders/{id}` (đọc `order.read`, ghi `order.write`).
- Kiểm thử: `BR01_rejectsPartyOfOtherCustomer`, `BR01_acceptsManualAddress`, `BR02_requiresPickupAndDelivery`, `BR02_pickupBeforeDelivery`, `BR02_windowFromBeforeTo`; gửi trùng `Idempotency-Key` trả kết quả cũ.

### P08-T02 · Tính trạng thái đơn

- `OrderStatusCalculator` hàm thuần theo bảng tab 2 (xét từ trên xuống, dòng đầu khớp là kết quả) và quy tắc đơn cha đã tách.
- Record `StopTaskChanged` trong `shared.events.dispatch` (chỉ khai báo; `dispatch` phát ở P09/P10, ADR-24). Listener trong `order` cập nhật `order_points.status`, `trip_id`, tính lại trạng thái đơn; idempotent.
- Phát `OrderStatusChanged` khi đổi; phát `OrderCompleted` khi đơn vào trạng thái cuối, mang đủ dữ liệu ở Đ-07 kèm `schemaVersion`.
- Kiểm thử jqwik: mọi tổ hợp trạng thái điểm cho đúng một trạng thái đơn, khớp bảng; ca đơn cha.

### P08-T03 · ORD-03 sửa, huỷ, hẹn lại

- Sửa đơn và huỷ bắt buộc lý do (nhóm `ORDER_EDIT`, `CANCEL`) → 422 `REASON_REQUIRED`; huỷ muộn (BR-04) khi điểm lấy đã `IN_PROGRESS`/xong hoặc chuyến đã chạy theo bản chép `StopTaskChanged` → `late_cancel = true`, giữ dữ liệu; phát `OrderCancelled` (dispatch nhận ở P10 để huỷ việc và báo tài xế).
- Hẹn lại (BR-05): `POST /orders/{id}/reschedule` tạo `OrderPoint` mới `attempt_no + 1`, `previous_point_id`; điểm cũ `FAILED` với `failure_party = CUSTOMER`.
- Kiểm thử: `BR04_cancelRequiresReason`, `BR04_lateCancelKeepsData`, `BR04_normalCancelBeforeTripStart`, `BR05_rescheduleCreatesNextAttempt`, `BR05_failurePartyCustomerNotCompanyFailure`.

### P08-T04 · ORD-02 tách đơn

- `POST /orders/{id}/split`: đơn con kế thừa khách, mã tham chiếu, điểm; cộng dồn kg, m³, số kiện bằng `BigDecimal`; vượt → 422 `SPLIT_EXCEEDS_PARENT`; phát `OrderSplit`.
- `OrderApi` trả "đơn có được gán vào chuyến không" (đơn cha đã tách: không) cho P09/P10.
- Kiểm thử: `BR03_blocksSplitExceedingParent`, `BR03_allowsSplitWithinParent`, `BR03_splitParentNotAssignable`.

### P08-T05 · ORD-04 đơn trả hàng

- `POST /orders/{id}/return`: tạo đơn `type = RETURN`, `return_of_order_id`; bắt buộc lý do (nhóm `FAILED`) và ảnh (BR-06).
- `OrderApi.createReturnOrder(...)` cho `dispatch` dùng ở P13 (luồng hàng còn trên xe, Đ-17).
- Kiểm thử: `BR06_returnRequiresReasonAndPhoto`, `BR06_returnLinksOriginalOrder`.

### P08-T06 · ORD-05 tìm kiếm và xuất Excel

- `GET /orders` lọc/sắp/phân trang bằng SQL `JdbcClient` (bộ dựng điều kiện có tham số), `pg_trgm` cho `code`, `customer_ref`; `AccessScope` theo chi nhánh.
- Xuất: `GET /orders/export` tạo việc trong `shared.export_jobs` → Apache POI `SXSSFWorkbook` → S3 → URL ký sẵn 1 giờ; `GET /exports/{id}` (`@AuthenticatedOnly`, người gọi không phải người tạo và không có quyền xuất tương ứng → 404, Đ-29). Việc xuất là khung chung dùng lại cho RPT-01, RPT-03.
- Kiểm thử: xuất 50.000 dòng không vượt bộ nhớ; `EXPLAIN` dùng chỉ mục (kiểm chính thức trên dữ liệu 1 năm ở P17).

### P08-T07 · Màn hình đơn hàng

- Danh sách có bộ lọc trên URL; biểu mẫu tạo/sửa (`useFieldArray` cho điểm và dòng hàng, chọn địa điểm từ danh mục hoặc ghim trên bản đồ, Zod khớp máy chủ); hộp thoại tách đơn (hiện phần còn lại); huỷ/hẹn lại chọn lý do từ danh mục, báo "huỷ muộn"; nút xuất có tiến độ rồi tải file.
- Playwright luồng 1 (tab 9): tạo đơn hai điểm giao, tách đơn, tìm lại theo mã tham chiếu.

### P08-T08 · Mẫu bảng kê để Kế toán duyệt (M3)

- Từ `ops/seed`, dựng 1–2 file Excel mẫu bảng kê (cột theo tab 2 § Dữ kiện phát sinh và yêu cầu RPT-01) để chủ dự án gửi Kế toán của khách duyệt. Đây là bản mẫu, không phải mã `settlement`; lưu ở `docs/mau-bang-ke/`.
- Kết quả duyệt là đầu vào bắt buộc của P15-T04.

## Tiêu chí ra phase

- [ ] BR-01…BR-06 (phần của `order`) có ca đúng và vi phạm.
- [ ] Mọi endpoint đơn có kiểm thử quyền 5 vai trò; `openapi.yaml` cập nhật.
- [ ] Playwright luồng 1 xanh.

## Điểm chặn / câu hỏi

- Mẫu bảng kê cần chủ dự án gửi khách (M3).
- File xuất (tab 6 dòng 75) lưu ở bucket nào? Tài liệu chỉ có ba bucket `…-proofs`, `…-static`, `…-backups` (ADR-10); plan P00 cũ ghi bucket `exports` nhưng không có căn cứ (Đ-30). Hỏi chủ dự án trước P08-T06.
