# P21 · Đơn định kỳ cho tuyến cố định – Kế hoạch chi tiết

> **For agentic workers:** REQUIRED SUB-SKILL: dùng superpowers:executing-plans để làm từng task. Bước dùng ô đánh dấu (`- [ ]`).

**Trạng thái:** đã làm T01…T03 trên ba nhánh nối tiếp (2026-12-15), chưa push. Lệch so với bản nháp: xem mục dưới.

**Goal:** Điều phối viên tạo một mẫu đơn định kỳ; mỗi giờ hệ thống sinh đơn cho ngày lấy hàng sắp tới, đúng một đơn một mẫu một ngày, qua cùng kiểm tra như đơn nhập tay.

**Architecture:** Hai bảng mới trong schema `ordering`. Lõi tạo đơn của `CreateOrderUseCase` tách thành `OrderCreationService` (component nội bộ, `Propagation.MANDATORY`, nhận `companyId` và `actorId` làm tham số) để việc nền dùng lại mà không giả vờ là người dùng. Việc nền `@SystemOnly` + ShedLock duyệt từng (mẫu, ngày), mỗi cặp một giao dịch riêng để một lỗi không làm hỏng cả lượt.

**Tech Stack:** Java 25, Spring Boot 4.1, Flyway, jqwik (hàm lịch), Testcontainers; React 19, antd 6, TanStack Query, RHF + Zod.

## Global Constraints

- `order` chỉ gọi `masterdata`, `settings` (`docs/01-kien-truc.md:59`). Không JOIN sang schema khác; khách, hợp đồng, địa điểm kiểm qua `MasterdataApi` như `OrderSupport.validate`.
- Quyền dùng `order.write`/`order.read`, **không** thêm mã quyền (Đ-49). Ma trận 5 vai trò × endpoint mới phải chạy trong `EndpointPermissionIT`.
- Giờ lấy hàng tính theo `Asia/Ho_Chi_Minh`; ngày lịch của giờ lấy hàng, **không** áp giờ cắt 04:00 (Đ-49, cột `pickup_date`).
- `domain/` không import Spring; `./mvnw verify` và `pnpm verify` xanh; `api/openapi.yaml` commit cùng thay đổi (máy này không Docker: lấy file do CI in ra).
- Không log số điện thoại, toạ độ (mẫu `template` chứa liên hệ điểm).

## Căn cứ

| Việc | Trích dẫn |
| --- | --- |
| Đ-49: BR-31, BR-32, DDL hai bảng, việc nền hằng giờ, `lead_days`, `skip_dates` | `docs/dinh-chinh-dac-ta.md:1933-1961` |
| Thuật ngữ `RecurringOrder` | `docs/02-nghiep-vu.md:24` |
| BR-31, BR-32 | `docs/02-nghiep-vu.md:178-179` |
| Bảng thuộc `order` | `docs/03-co-so-du-lieu.md:368` |
| API `/recurring-orders` (GET, POST, PUT), `pause`/`resume`/`archive`, `preview?days=` | `docs/04-api-su-kien.md:106-108` |
| Việc nền "Sinh đơn định kỳ", hằng giờ, `order` | `docs/01-kien-truc.md:104` |
| Khoá `order.recurring_lead_days = 1` | `docs/dinh-chinh-dac-ta.md:518` |
| Quyền `order.write`/`order.read` | `docs/dinh-chinh-dac-ta.md:1935` |
| Mẫu chức năng ORD-06 | `docs/10-ke-hoach-dot.md:66` |
| Mẫu việc nền | `fleet/application/DocumentReminderJob.java:52-56` |
| Tạo đơn hiện có, BR-01/BR-02 | `order/application/CreateOrderUseCase.java:105-183`, `OrderSupport.validate` |
| Cách đã tách dịch vụ dùng chung | `OrderReturnService` (dùng bởi `CreateReturnOrderUseCase`) |
| Form sao chép đơn (P19-T03) | `frontend/apps/admin/src/features/orders/orderForm.ts` (`copyFormValues`) |

## Hiện trạng và khảo sát (2026-12-15)

1. P18-T05 (Đ-49) và P19-T03 đã `XONG`; chưa có mã `recurring` nào trong `backend/src`.
2. `CreateOrderUseCase.handle` lấy `actorId` bằng `context.currentActor().map(Actor::userId).orElseThrow()`. Việc nền chạy dưới `Actor.system()` có `userId = null` nên **không gọi thẳng được**; còn `UseCaseAuthorizationManager` từ chối `@RequiresPermission` với system. Phải tách lõi (L1).
3. `orders.created_by` cho phép null; bảng khác cùng quy ước. Đơn sinh tự động có thể để `created_by` là người tạo mẫu (đề xuất) hoặc null.
4. Chưa có khoá `order.recurring_lead_days` trong `SettingKey` lẫn `R__zz_settings_defaults.sql`, dù tab đã liệt kê.
5. `SourceChannel` không có giá trị "định kỳ", Đ-49 cũng không thêm (L2).
6. Chưa có điểm cuối chỉ-bật-ở-e2e nào để Playwright kích việc nền (L3).
7. Việc nền cần duyệt mọi công ty; các job hiện có truy vấn theo dòng dữ liệu và lấy `company_id` từ đó (`DocumentReminderJob`).

## Lệch so với đặc tả (cần chủ dự án duyệt)

| # | Chỗ lệch | Đề xuất | Ghi vào |
| --- | --- | --- | --- |
| L1 | File phase nói "gọi đúng đường tạo đơn hiện có"; use case đó đòi người dùng đăng nhập | Tách `OrderCreationService` dùng chung, hành vi và sự kiện `OrderCreated` giữ nguyên | Không cần Đ-xx (chi tiết hiện thực) |
| L2 | File phase nói "nguồn đơn ghi là định kỳ" nhưng `source_channel` không có giá trị đó | Dùng `sourceChannel` lưu trong `template` (mặc định `OTHER`); đánh dấu đơn sinh từ mẫu bằng JOIN `recurring_order_runs.order_id` (cùng schema `ordering`, hợp lệ). **Không thêm** `RECURRING` vào enum | Đ-53 ngắn nếu duyệt |
| L3 | "Endpoint thử chỉ ở profile e2e" chưa có tiền lệ | Xem Task C: chạy Playwright bằng cách đặt `order.recurring_lead_days` đủ lớn để job sinh đơn, hoặc kích job qua endpoint trong profile `e2e`. Hỏi chủ dự án chọn cách | Đ-xx nếu thêm endpoint |

## Đã làm khác bản nháp (2026-12-15)

- L2 chốt: không thêm `RECURRING` vào `source_channel`; ghi ở Đ-53.
- L3: không thêm endpoint e2e. Playwright chỉ kiểm tạo mẫu, xem trước, tạm dừng/chạy lại, "Lưu đơn này thành định kỳ"; việc sinh đúng một đơn do `GenerateRecurringOrdersIT` kiểm trên PostGIS (chưa chạy được ở máy này, chờ CI).
- Hợp đồng hết hạn ghi `CONTRACT_EXPIRED` vào lần chạy (không bỏ lặng), xem Đ-53.
- Bảng điều phối chưa đánh dấu đơn định kỳ (cần đổi `OrderCreated` và bản sao ở `dispatch`); danh sách và chi tiết đơn đã đánh dấu.
- `api/openapi.yaml` và `schema.d.ts` viết tay; lấy bản chuẩn từ bước "api/openapi.yaml khớp bản trong repo" của CI.

## Điểm chặn (không chặn mã)

| Việc | Chờ gì |
| --- | --- |
| Tiêu chí ra phase 3: nhập tuyến thật, kiểm một tuần | Danh sách tuyến cố định thật của khách (P18-T01), `staging` (P03) |
| Ngày lễ | Chưa có lịch lễ chung; dùng `skip_dates` từng mẫu (đã chốt ở Đ-49) |

Thứ tự: A → B → C. Mỗi task một PR (< ~400 dòng không tính mã sinh).

---

### Task A (P21-T01, nhánh `feat/ORD-06-recurring-model`): mô hình, lịch lặp, lưu trữ

**Files (tạo mới):**
- `backend/src/main/resources/db/migration/V2026121510xx__ordering_create_recurring_orders.sql` (đúng DDL `Đ-49`; cột chung theo bảng khác của `ordering`; check `weekdays <@ array[1..7]`, `valid_to >= valid_from`; chỉ mục `(company_id, archived_at)`)
- thêm khoá vào `settings/SettingKey.java` (`ORDER_RECURRING_LEAD_DAYS = integer("order.recurring_lead_days", 1, 0, 14)`) và `R__zz_settings_defaults.sql`
- `order/domain/RecurrenceSchedule.java` (record thuần): `List<LocalDate> pickupDates(LocalDate from, LocalDate to)` trả các ngày trong `[from, to]` khớp `weekdays`, nằm trong `[validFrom, validTo]`, trừ `skipDates`
- `order/domain/RecurringTemplate.java`: giờ trong ngày + lệch ngày → `Instant` theo `Asia/Ho_Chi_Minh` cho từng điểm
- `order/infrastructure/RecurringOrderStore.java` (JdbcClient)

**Kiểm thử trước (đỏ):**
- [ ] `RecurrenceSchedulePropertyTest` (jqwik): không ngày nào ngoài hiệu lực; không trùng; đúng thứ trong tuần; `skipDates` không bao giờ xuất hiện; `BR32_skipsPausedOutsideRangeAndSkipDates`
- [ ] `RecurringTemplateTest`: giờ 22:00 lệch +1 ngày qua nửa đêm; không phụ thuộc múi giờ máy chạy
- [ ] `RecurringOrderStoreIT`: ràng buộc `unique (recurring_order_id, pickup_date)` chặn dòng thứ hai (`BR31_uniqueRunPerPickupDate`); `ddl-auto=validate` xanh
- [ ] Lệnh: `cd backend && ./mvnw verify -DskipITs` (IT chạy trên CI)

**Mã:** viết tối thiểu cho xanh; thêm khoá cài đặt vào seed; cập nhật `docs/03-co-so-du-lieu.md` nếu tab còn thiếu cột so với Đ-49.

**Commit:** `feat(order): ORD-06 mô hình mẫu đơn định kỳ và hàm lịch lặp (BR-31, BR-32)`

---

### Task B (P21-T02, nhánh `feat/ORD-06-recurring-job`): use case và việc nền

**Files:**
- Sửa `order/application/CreateOrderUseCase.java`: chuyển thân sang `OrderCreationService.create(companyId, actorId, cmd)`; use case chỉ còn kiểm quyền, lấy `actorId`, gọi dịch vụ. Hành vi cũ không đổi (kiểm thử `OrderApiIT` hiện có phải xanh nguyên văn).
- Mới trong `order/application/`: `CreateRecurringOrderUseCase`, `UpdateRecurringOrderUseCase`, `PauseRecurringOrderUseCase` (+ `Resume`, `Archive`), `ListRecurringOrdersUseCase`, `PreviewRecurringOrderUseCase`, `GenerateRecurringOrdersJob` (`@SystemOnly @Scheduled(cron="0 5 * * * *", zone=…) @SchedulerLock(name="order.recurringGenerate")`)
- `order/web/RecurringOrderController.java` với `@UseCaseEndpoint`; DTO trong `RecurringOrderDtos.java`
- `api/openapi.yaml`, `packages/api-client` (`pnpm gen:api`)

**Thuật toán job (mỗi lần):**
1. `today` theo giờ Việt Nam; `to = today + order.recurring_lead_days` của từng công ty.
2. Lấy mẫu `archived_at is null and paused_at is null` có hiệu lực giao `[today, to]`.
3. Với mỗi (mẫu, ngày) từ `RecurrenceSchedule`: mở giao dịch riêng; `insert … on conflict (recurring_order_id, pickup_date) do nothing` để giữ chỗ; nếu dòng đã có `order_id` thì bỏ qua (BR-31); chưa có thì gọi `OrderCreationService`; thành công → ghi `order_id`, xoá `error_code`; `BusinessRuleViolation` → ghi `error_code`, **không** tạo đơn, lần sau thử lại đúng dòng đó (BR-32).
4. Hợp đồng hết hạn: để `OrderSupport.validate` báo lỗi và ghi vào lần chạy (không viết lại kiểm tra).

**Kiểm thử trước (đỏ), tên mang BR:**
- [ ] `BR31_secondRunSameDayCreatesNoSecondOrder` (IT: chạy job hai lần → một đơn)
- [ ] `BR31_twoInstancesRaceCreatesOneOrder` (hai luồng cùng gọi lõi sinh, chỉ một đơn)
- [ ] `BR32_pausedTemplateGeneratesNothing`, `BR32_archivedTemplateGeneratesNothing`, `BR32_outsideValidRangeGeneratesNothing`, `BR32_skipDateGeneratesNothing`
- [ ] `BR32_expiredContractRecordsErrorAndCreatesNoOrder`; `BR32_retryUpdatesSameRunRowAfterFix`
- [ ] `BR32_generatedOrderGoesThroughBR01BR02` (điểm thiếu/khách lưu trữ → lỗi như đơn tay)
- [ ] `RecurringOrderApiIT`: tạo, sửa (`VERSION_CONFLICT` 409), tạm dừng, chạy lại, lưu trữ, `preview`; sửa mẫu không đổi đơn đã sinh
- [ ] `EndpointPermissionIT`: mỗi endpoint mới × 5 vai trò
- [ ] ArchUnit: `@UseCaseEndpoint`, job là `@SystemOnly`, không gọi trực tiếp
- [ ] Lệnh: `./mvnw verify -DskipITs` cục bộ; CI chạy `*IT`

**Rủi ro cần thử sớm:** mở giao dịch riêng bên trong job (`TransactionTemplate` hoặc bean `REQUIRES_NEW`) có vướng `UseCaseRules` (Đ-32: phương thức mở giao dịch trong `application` bị coi là use case). Nếu vướng, đặt bước "sinh một cặp" trong bean `REQUIRES_NEW` cũng đánh dấu `@SystemOnly`, hoặc gọi qua `TransactionTemplate` trong `infrastructure/`.

**Commit:** `feat(order): ORD-06 CRUD mẫu định kỳ và việc nền sinh đơn (BR-31, BR-32)`

---

### Task C (P21-T03, nhánh `feat/ORD-06-recurring-ui`): màn hình

**Files:**
- `frontend/apps/admin/src/features/recurring-orders/` (`RecurringOrdersPage.tsx`, `RecurringOrderFormPage.tsx`, `recurringForm.ts`, `vi.ts`, test)
- nút "Lưu đơn này thành định kỳ" trong `OrderDetailPage.tsx`, dùng `copyFormValues` để điền sẵn
- đánh dấu đơn sinh từ mẫu: thêm `recurringOrderId` vào `OrderListView`/`OrderDetailView` (thêm trường, không đổi cũ; JOIN `recurring_order_runs` trong `OrderStore`), cột/nhãn trên bảng đơn và bảng điều phối
- `packages/domain`: nhãn trạng thái mẫu (đang chạy, tạm dừng, lưu trữ)
- `frontend/apps/admin/e2e/recurring-orders.spec.ts`

**Kiểm thử trước:**
- [ ] Vitest: `recurringForm` (Zod: ít nhất một thứ trong tuần, `validTo >= validFrom`, khung giờ hợp lệ), chuỗi từ `vi.ts`, định dạng `dd/MM/yyyy HH:mm`
- [ ] Playwright: tạo mẫu → sinh đơn (cách kích: chờ L3) → đơn xuất hiện, mang nhãn "định kỳ"
- [ ] Lệnh: `cd frontend && pnpm verify`

**Commit:** `feat(admin): ORD-06 màn hình mẫu đơn định kỳ`

---

## Kết thúc phase

- [ ] `README.md` đặt P21 `ĐANG LÀM` khi bắt đầu Task A, `XONG` khi hai tiêu chí đầu đạt; tiêu chí `staging` ghi là còn mở (chờ P03 và danh sách tuyến)
- [ ] `docs/00-tong-quan.md:39` và `docs/01-kien-truc.md:104`, `04-api-su-kien.md:106-108` bỏ chữ "chưa hiện thực" khi mã đã merge
