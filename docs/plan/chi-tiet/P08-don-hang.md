# Plan chi tiết P08 · Đơn hàng (ORD-01…ORD-05, BR-01…BR-06)

> Nhánh: `feat/P08-orders` (từ `master` `634a334`) · Quyết định điểm chặn đã chốt: file xuất Excel/PDF (`P08-T06`, `RPT-01`, `RPT-03`) dùng chung bucket `proofs` với prefix `exports/` và thêm lifecycle rule tự xoá sau 7 ngày trong `infra/terraform/modules/tms-env/s3.tf`.

## Quyết định bổ sung (2026-12-07, Đ-35)

- Sửa đơn không xoá dòng; đơn khác `UNASSIGNED` không đổi được điểm và dòng hàng.
- Chưa làm: lọc đơn theo chi nhánh (`order` không được gọi `identity`); ghi ở `docs/plan/README.md` § Điểm cần chủ dự án quyết.

## Danh sách task & phạm vi chi tiết

### `P08-T01` · ORD-01 tạo đơn & cập nhật đơn
- **Migration**: `V202612061200__ordering_create_tables.sql`
  - Bảng `ordering.orders`, `ordering.order_points`, `ordering.order_items` khớp 100% DDL `docs/03-co-so-du-lieu.md`.
  - Chỉ mục: `(company_id, status, created_at desc)`, `(company_id, customer_id, created_at desc)`, GIN `pg_trgm` trên `code` và `customer_ref`, chỉ mục khoá ngoại trên `order_points(order_id)`, `order_points(trip_id)`, `order_items(order_id)`, `orders(parent_order_id)`, `orders(return_of_order_id)`.
- **Mở rộng `MasterdataApi`**:
  - `customerExists(companyId, customerId)`
  - `partyBelongsToCustomer(companyId, partyId, customerId)`
  - `contractBelongsToCustomer(companyId, contractId, customerId)`
  - `locationExists(companyId, locationId)`
- **Domain (`order/domain`)** — thuần Java, không Spring, ≥ 90% coverage:
  - `OrderType`, `SourceChannel`, `OrderStatus`, `OrderPointType`, `OrderPointStatus`, `FailureParty`
  - `OrderValidator`:
    - **BR-01**: đúng 1 `customerId`; `contractId` (nếu có) thuộc khách đó; mỗi điểm có `partyId` thuộc khách đó hoặc địa chỉ nhập tay (`addressText` không rỗng); `locationId` (nếu có) tồn tại.
    - **BR-02**: ≥ 1 `PICKUP` và ≥ 1 `DELIVERY`; mọi `PICKUP` có `seq` nhỏ hơn ít nhất 1 `DELIVERY` (điểm lấy đứng trước điểm giao); `windowFrom < windowTo` khi cả hai khác null; `items` (nếu có) `quantity > 0`.
- **Events (`shared.events.order`)**:
  - `OrderCreated`, `OrderUpdated`
- **Application & Web (`order/application`, `order/web`)**:
  - `CreateOrderUseCase` (`@RequiresPermission(Permission.ORDER_WRITE)`): hỗ trợ `Idempotency-Key` (dùng `IdempotencyStore` hoặc lưu khoá `order:create`), sinh mã `DH-yymm-nnnnn` (`CodeGenerator`, `CodePrefix.DH`), chép `paperwork_required` & `paperwork_return_required` từ `MasterdataApi.findCustomerProofRules` (Đ-24), phát `OrderCreated`, ghi `AuditRecord`.
  - `GetOrderUseCase` (`@RequiresPermission(Permission.ORDER_READ)`), `UpdateOrderUseCase` (`@RequiresPermission(Permission.ORDER_WRITE)` — yêu cầu `reasonCode` thuộc nhóm `ORDER_EDIT` theo BR-04).
  - `OrderController`: `GET /api/v1/orders/{id}`, `POST /api/v1/orders`, `PUT /api/v1/orders/{id}` (mọi DTO lồng đặt tên duy nhất, không đụng OpenAPI).
- **Kiểm thử bắt buộc**:
  - `BR01_rejectsPartyOfOtherCustomer`, `BR01_acceptsManualAddress`, `BR02_requiresPickupAndDelivery`, `BR02_pickupBeforeDelivery`, `BR02_windowFromBeforeTo`, idempotency IT.

### `P08-T02` · Tính trạng thái đơn (`OrderStatusCalculator`) & `StopTaskChanged`
- **Domain (`order/domain`)**:
  - `OrderStatusCalculator`: hàm thuần tính `OrderStatus` từ danh sách `OrderPointSnapshot` (xét từ trên xuống theo bảng tab 2: `CANCELLED` → `UNASSIGNED` → `RESCHEDULED` → `ASSIGNED` → `PICKING_UP` → `IN_TRANSIT` → `PARTIALLY_DONE` → `FAILED` → `DONE_WITH_ISSUES` → `DONE`) và quy tắc đơn cha đã tách (`computeParentStatus`).
- **Events**:
  - `shared.events.dispatch.StopTaskChanged` (chỉ khai báo record, `dispatch` phát ở P09/P10, ADR-24, Đ-29).
  - `shared.events.order.OrderStatusChanged`, `shared.events.order.OrderCompleted` (`implements CarriedStateEvent`, `schemaVersion = 1`, mang đủ dữ liệu Đ-07 cho `settlement`).
- **Application**:
  - `StopTaskChangedListener` (`@SystemOnly`, `@ApplicationModuleListener`, idempotent qua `ProcessedEventRegistry`): cập nhật `order_points.status`, `trip_id`, tính lại `orders.status` và cập nhật đơn cha nếu có; phát `OrderStatusChanged` / `OrderCompleted`.
- **Kiểm thử bắt buộc**:
  - jqwik property test (`OrderStatusCalculatorPropertyTest`): mọi tổ hợp trạng thái điểm & đơn con cho đúng 1 trạng thái khớp bảng.

### `P08-T03` · ORD-03 sửa, huỷ (BR-04), hẹn lại (BR-05)
- **Events**: `shared.events.order.OrderCancelled`.
- **Domain**: `OrderLifecyclePolicy` (`isLateCancel(points, tripStatuses)`, `canCancel`, `canReschedule`).
- **Application & Web**:
  - `CancelOrderUseCase` (`POST /api/v1/orders/{id}/cancel`, `@RequiresPermission(Permission.ORDER_WRITE)`): bắt buộc `reasonCode` nhóm `CANCEL` → 422 `REASON_REQUIRED`; kiểm huỷ muộn BR-04 (điểm lấy đã `IN_PROGRESS`/xong hoặc có `trip_id` đang chạy → `late_cancel = true`, giữ nguyên dữ liệu); phát `OrderCancelled`, ghi `AuditRecord`.
  - `RescheduleOrderUseCase` (`POST /api/v1/orders/{id}/reschedule`, `@RequiresPermission(Permission.ORDER_WRITE)`): bắt buộc `reasonCode` nhóm `RESCHEDULE`; đánh dấu điểm giao cũ `FAILED` với `failure_party = CUSTOMER`, tạo `order_points` mới với `attempt_no + 1` và `previous_point_id`, tính lại `orders.status` (`RESCHEDULED`).
- **Kiểm thử bắt buộc**:
  - `BR04_cancelRequiresReason`, `BR04_lateCancelKeepsData`, `BR04_normalCancelBeforeTripStart`, `BR05_rescheduleCreatesNextAttempt`, `BR05_failurePartyCustomerNotCompanyFailure`.

### `P08-T04` · ORD-02 tách đơn (BR-03) & `OrderApi`
- **Events**: `shared.events.order.OrderSplit`.
- **Domain**: `OrderSplitPolicy` cộng dồn `weightKg`, `volumeM3` (`BigDecimal`), `packages`, `pallets` của tất cả đơn con (gồm các đơn con đã có + đơn con mới) so với đơn cha; vượt → 422 `SPLIT_EXCEEDS_PARENT`.
- **Application & Web**:
  - `SplitOrderUseCase` (`POST /api/v1/orders/{id}/split`, `@RequiresPermission(Permission.ORDER_WRITE)`): tạo danh sách đơn con kế thừa `customerId`, `contractId`, `customerRef`, `sourceChannel`, `paperwork*`, sao chép `order_points`, cập nhật tổng số liệu từng đơn con, phát `OrderSplit`, tính lại trạng thái đơn cha.
  - `OrderApi` (công khai ở `vn.anlogistics.tms.order`): `isOrderAssignable(companyId, orderId)` (đơn cha đã tách → `false`), `createReturnOrder(...)` (dùng cho P08-T05 và P13).
- **Kiểm thử bắt buộc**:
  - `BR03_blocksSplitExceedingParent`, `BR03_allowsSplitWithinParent`, `BR03_splitParentNotAssignable`.

### `P08-T05` · ORD-04 đơn trả hàng (BR-06)
- **Application & Web**:
  - `CreateReturnOrderUseCase` (`POST /api/v1/orders/{id}/return`, `@RequiresPermission(Permission.ORDER_WRITE)`): bắt buộc `reasonCode` (nhóm `FAILED`) và ≥ 1 `photoKey` → 422 `REASON_REQUIRED` / `PROOF_REQUIRED`; tạo đơn `type = RETURN`, `return_of_order_id = originalId`, đảo chiều điểm lấy/giao hoặc dùng điểm chỉ định, phát `OrderCreated`, ghi `AuditRecord`.
- **Kiểm thử bắt buộc**:
  - `BR06_returnRequiresReasonAndPhoto`, `BR06_returnLinksOriginalOrder`.

### `P08-T06` · ORD-05 tìm kiếm & xuất Excel (`shared.export_jobs`, `SXSSFWorkbook`, S3 `proofs/exports/`)
- **Migration**: `V202612061230__shared_create_export_jobs.sql` (`shared.export_jobs`: `id`, `company_id`, `created_by`, `kind`, `required_permission`, `status`, `file_key`, `error_message`, `row_count`, `created_at`, `completed_at`).
- **Infra**: cập nhật `infra/terraform/modules/tms-env/s3.tf` thêm lifecycle rule tự xoá prefix `exports/` trên bucket `proofs` sau 7 ngày; `application.yaml` mặc định `bucket-exports: ${TMS_S3_BUCKET_EXPORTS:${TMS_S3_BUCKET_PROOFS:anl-tms-proofs}}`.
- **Application & Web**:
  - `SearchOrdersUseCase` (`GET /api/v1/orders`, `@RequiresPermission(Permission.ORDER_READ)`): lọc `q` (`pg_trgm` `code`/`customer_ref`), `status`, `customerId`, `branchId`, `fromDate`, `toDate`, phân trang + `AccessScope` theo chi nhánh.
  - Khung xuất chung trong `shared` (`ExportJobStore`, `GetExportJobUseCase` `@AuthenticatedOnly` kiểm `created_by` hoặc quyền tương ứng → 404 theo Đ-29, `ExportController` `GET /api/v1/exports/{id}`).
  - `ExportOrdersUseCase` (`GET /api/v1/orders/export`, `@RequiresPermission(Permission.ORDER_READ)`): tạo `export_jobs`, xuất streaming `SXSSFWorkbook(100)` ghi lên `FileStorage.Bucket.EXPORTS` key `exports/orders/<companyId>/<jobId>.xlsx`, trả presigned URL 1 giờ.
- **Kiểm thử bắt buộc**:
  - Unit test xuất 50.000 dòng bằng `SXSSFWorkbook` không OOM; `EndpointPermissionIT` đủ mọi endpoint mới.

### `P08-T07` · Màn hình đơn hàng (`apps/admin`) & Playwright luồng 1
- Danh sách `/orders` có bộ lọc trên URL (`q`, `status`, `customerId`), bảng phân trang, nút xuất Excel (polling `/exports/{id}` rồi mở link tải).
- Biểu mẫu tạo/sửa đơn (`useFieldArray` cho điểm lấy/giao & dòng hàng, chọn khách hàng/địa điểm từ danh mục hoặc nhập tay, Zod khớp BR-01/BR-02).
- Hộp thoại tách đơn (hiển thị khối lượng/thể tích/kiện còn lại), huỷ đơn (chọn lý do `CANCEL`, cảnh báo huỷ muộn), hẹn lại (`RESCHEDULE`), tạo đơn trả hàng (`FAILED` + ảnh).
- Playwright luồng 1 (`frontend/e2e/orders.spec.ts`): tạo đơn 2 điểm giao, tách đơn, tìm lại theo mã tham chiếu.

### `P08-T08` · Mẫu bảng kê Excel để Kế toán duyệt (M3)
- Sinh 2 file Excel mẫu bảng kê theo khách hàng (theo đơn, theo điểm) bằng `ops/seed/MauBangKe.java` vào `docs/mau-bang-ke/`. Không làm mẫu cho nhà xe thuê ngoài: RPT-01 chỉ có bảng kê theo khách hàng.
- Kèm `docs/mau-bang-ke/README.md` mô tả cột để chủ dự án gửi Kế toán khách hàng duyệt trước P15-T04.
