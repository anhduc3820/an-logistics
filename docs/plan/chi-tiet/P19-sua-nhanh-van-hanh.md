# P19 · Sửa nhanh cho khớp vận hành: kế hoạch chi tiết

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans. Đọc thêm `docs/plan/P19-sua-nhanh-theo-van-hanh.md` nếu cần bối cảnh. Ô `- [ ]` để theo dõi.

**Goal:** sửa những chỗ hệ thống lệch với cách khách vận hành (Đ-48), không thêm phạm vi giai đoạn 1.

**Architecture:** không thêm phân hệ, lời gọi mới giữa phân hệ, sự kiện hay quyền. Ba khoá cài đặt mới đọc qua `SettingsApi`; view `reporting` đọc `settings.settings`. Mỗi task một nhánh, một PR vào `master`.

**Tech Stack:** Java 25, Spring Boot 4.1, JdbcClient, Flyway, React 19, antd 6, React Hook Form + Zod, Vitest, Playwright.

## Global Constraints

- Không sửa migration đã commit; view đổi bằng migration mới `create or replace view` (giữ tên và kiểu cột).
- Tên, mã lỗi, khoá đúng Đ-48 và Đ-12: `WECHAT`, `MAX_CUSTOMERS_PER_TRIP`, `paperwork.on_time_days` = 1, `business_day.cutoff_time` = `"04:00"`, `dispatch.max_customers_per_trip` = 2.
- Đổi API chỉ cộng thêm; `api/openapi.yaml` sinh lại và commit cùng PR. Máy không có Docker: file này và `*IT` chỉ chạy trên CI (`CLAUDE.md` § Commands).
- Chữ giao diện trong `vi.ts`; mã cảnh báo trong `packages/domain`.
- Trước mỗi commit: `spec-reviewer`, `tms-done-check`.
- Lệnh tại máy: `cd backend && ./mvnw verify -DskipITs`; `cd frontend && pnpm verify`.

## Căn cứ

| Nội dung | Ở đâu |
|---|---|
| Đ-48 (6 điểm) | `docs/dinh-chinh-dac-ta.md:1922-1931` |
| Khoá cài đặt mới | `docs/dinh-chinh-dac-ta.md:514-516` |
| BR-09, BR-18, BR-23 | `docs/02-nghiep-vu.md:156,165,170` |
| Người bốc xếp, Qua đêm | `docs/02-nghiep-vu.md:195-196` |
| Chứng từ gốc đúng hạn | `docs/02-nghiep-vu.md:218` |
| `orders.source_channel` | `docs/03-co-so-du-lieu.md:67` |
| `STOP_WORK_STARTED`, `TASK_COMPLETED` | `docs/05-ung-dung-tai-xe.md:64-65` |

## Lệch so với đặc tả và file phase

1. **T01:** file phase yêu cầu "lọc theo kênh", nhưng hiện không có bộ lọc theo kênh. Không thêm; chỉ kiểm tạo, đọc, xuất.
2. **T05:** Đ-48 chỉ nêu xếp kỳ, báo cáo theo ngày, ngày của ca và "Qua đêm". Bộ lọc ngày ở bảng điều phối và danh sách chuyến **giữ theo 00:00**. "Ngày của ca" chưa có chỗ dùng (P26).
3. **T05:** view báo cáo tính trực tiếp, nên đổi giờ cắt sẽ đổi số báo cáo quá khứ. Bảng kê đã chốt không đổi (BR-24).
4. **T08** bỏ khỏi đợt này (cập nhật ở đầu file phase).

## Thứ tự

T01 → T02 → T03 → T04 (không chờ gì) → T07 → T06 → T05a → T05b. T05 làm sau cùng vì chạm xếp kỳ và mọi view.

---

## P19-T01 · Kênh WeChat — nhánh `fix/ORD-01-wechat-channel`

**Files**
- Create: `backend/src/main/resources/db/migration/V202612141000__ordering_add_wechat_channel.sql`
- Modify: `order/domain/SourceChannel.java`, `frontend/apps/admin/src/features/orders/orderForm.ts:53`, `.../orders/vi.ts:93`, `api/openapi.yaml`, `packages/api-client/src/generated/schema.d.ts`
- Test: `backend/src/test/java/vn/anlogistics/tms/order/OrderApiIT.java`, `.../orders/orderForm.test.ts`

- [ ] Viết kiểm thử đỏ: IT `ORD01_createsOrderFromWeChat` (POST với `"sourceChannel":"WECHAT"` → 201, GET trả `WECHAT`; xuất Excel có dòng đó); Vitest `orderFormSchema.shape.sourceChannel.parse('WECHAT')`.
- [ ] Migration:

```sql
alter table ordering.orders drop constraint orders_source_channel_check;
alter table ordering.orders add constraint orders_source_channel_check
  check (source_channel in ('PHONE','ZALO','WECHAT','EMAIL','OTHER'));
```

- [ ] Thêm `WECHAT` sau `ZALO` ở enum và `z.enum`; `channels.WECHAT: 'WeChat'`.
- [ ] `pnpm gen:api` sau khi lấy `openapi.yaml` từ CI (bước "api/openapi.yaml khớp bản trong repo"); commit `feat(order): ORD-01 thêm kênh WeChat (Đ-48)`.

## P19-T02 · Tài xế mặc định theo xe — nhánh `feat/DSP-02-default-driver`

**Files**
- Modify: `fleet/FleetApi.java` (`VehicleInfo` thêm `@Nullable UUID defaultDriverId`) và nơi tạo nó (Grep `new FleetApi.VehicleInfo`, `new VehicleInfo`); `dispatch/application/ListEligibleDriversUseCase.java`
- Modify: `frontend/apps/admin/src/features/fleet/VehiclesPage.tsx`, `fleet/vi.ts`, `dispatch/AssignDialog.tsx`
- Test: `dispatch/TripAssignmentIT.java`, `dispatch/dispatch.test.tsx`, test của `VehiclesPage`

**Interfaces:** `EligibleDriverView(UUID driverId, String fullName, List<String> reasons, List<String> warnings, boolean defaultForVehicle)`; tài xế mặc định đứng đầu danh sách.

- [ ] IT đỏ: `DSP02_defaultDriverListedFirst`, `BR08_defaultDriverStillChecked` (GPLX hết hạn → `defaultForVehicle = true` và `reasons` có `LICENSE_EXPIRED`; gán vẫn 422).
- [ ] Use case: trong `map`, `boolean isDefault = vehicle != null && d.id().equals(vehicle.defaultDriverId());`, rồi `.sorted(Comparator.comparing(EligibleDriverView::defaultForVehicle).reversed())` trước `.toList()`.
- [ ] Vitest đỏ: chọn xe → ô tài xế tự có tài xế mặc định; tài xế mặc định có `DRIVER_ON_LEAVE` hoặc có `reasons` → ô trống.
- [ ] `AssignDialog`, không dùng effect:

```ts
const suggested = drivers.data?.find(
  (d) => d.defaultForVehicle && !d.reasons?.length && !d.warnings?.includes('DRIVER_ON_LEAVE'),
);
const chosenDriverId = driverId ?? suggested?.driverId;
```

  Dùng `chosenDriverId` cho `value`, thân POST và `okButtonProps`.
- [ ] Form xe: thêm `defaultDriverId: z.string()` vào `vehicleFormSchema`, `Select` có `allowClear` lấy từ `GET /api/v1/drivers` (queryKey `['drivers','options']`), gửi `undefined` khi trống, điền lại khi sửa. Kiểm thử: lưu gửi đúng `defaultDriverId`; sửa xe khác trường không làm mất giá trị.
- [ ] Commit `feat(dispatch): DSP-02 gợi ý tài xế mặc định của xe (BR-08)`.

## P19-T03 · "Tạo đơn tương tự" — nhánh `feat/ORD-01-copy-order`

**Files**
- Modify: `orders/orderForm.ts`, `orders/OrderFormPage.tsx`, `orders/OrderDetailPage.tsx`, `orders/OrdersPage.tsx`, `orders/vi.ts`, `router.tsx:219`
- Test: `orders/orderForm.test.ts`, `frontend/e2e/orders.spec.ts`

**Interfaces:** `copyFormValues(detail: OrderDetail): OrderFormValues`; route `/orders/new?from=<orderId>`.

- [ ] Vitest đỏ: kết quả giữ khách, hợp đồng, điểm, dòng hàng, loại xe; `customerRef`, `notes`, mọi `windowFrom`, `windowTo` rỗng.
- [ ] Hàm:

```ts
export function copyFormValues(detail: OrderDetail): OrderFormValues {
  const values = toFormValues(detail);
  return {
    ...values,
    customerRef: '',
    notes: '',
    points: values.points.map((p) => ({ ...p, windowFrom: '', windowTo: '' })),
  };
}
```

- [ ] `newOrderRoute` thêm `validateSearch` (`from: text(search['from'])`). Có `from`: tải `GET /api/v1/orders/{id}`, truyền `copyFormValues` làm giá trị đầu của form **tạo** (`detail` vẫn `null`), `key={from}`. `Idempotency-Key` mới theo lần dựng component, không cần mã thêm.
- [ ] Nút `ORDERS_VI.createSimilar = 'Tạo đơn tương tự'` ở chi tiết và dòng danh sách, bọc `<Can permission="order.write">`.
- [ ] Playwright: thêm một bước vào luồng 1. Commit `feat(order): ORD-01 tạo đơn tương tự`.

## P19-T04 · Hạn nộp chứng từ gốc — nhánh `feat/RPT-03-paperwork-days`

**Files**
- Create: `db/migration/V202612141100__reporting_paperwork_on_time_setting.sql`
- Modify: `settings/SettingKey.java`, `R__zz_settings_defaults.sql` (cả số "22" ở chú thích), `SettingValidatorTest.java:17` (23), `SettingsCacheIT.java` (23)
- Test: `reporting/ReportingViewsIT.java`

- [ ] IT đỏ: đơn nộp chứng từ sau giao 3 ngày: mặc định → không đúng hạn; đặt `7` → đúng hạn.
- [ ] `PAPERWORK_ON_TIME_DAYS = integer("paperwork.on_time_days", 1, 1, 60)`, thêm vào `ALL`; dòng `('paperwork.on_time_days', '1'::jsonb)`.
- [ ] Migration: `create or replace view reporting.v_orders` chép nguyên định nghĩa ở `V202612121000…:183-211`, thay dòng cuối của `select` bằng:

```sql
       coalesce(pw.received_at <= done.last_delivery_at
                + make_interval(days => coalesce((select (s.value #>> '{}')::int from settings.settings s
                     where s.company_id = o.company_id and s.key = 'paperwork.on_time_days'), 1)),
                false) as paperwork_on_time
```

- [ ] Commit `feat(reporting): RPT-03 hạn chứng từ gốc theo tham số (Đ-48)`.

## P19-T07 · Cảnh báo quá số khách — nhánh `feat/DSP-02-max-customers`

**Files**
- Modify: `settings/SettingKey.java`, seed, hai kiểm thử đếm khoá (24); `dispatch/domain/EligibilityPolicy.java`, `dispatch/application/AssignmentCheck.java`; `frontend/packages/domain/src/statuses.ts`
- Test: `dispatch/domain/EligibilityPolicyTest.java`

- [ ] Test đỏ `BR09_warnsWhenMoreThanMaxCustomers` (3 khách, ngưỡng 2), `BR09_noWarningAtLimit` (2 khách).
- [ ] `TripFacts` thêm `int maxCustomers` (sửa các chỗ dựng trong test); trong `vehicle(...)`:

```java
if (trip.noShareByCustomer().size() > trip.maxCustomers()) {
    warnings.add("MAX_CUSTOMERS_PER_TRIP");
}
```

- [ ] `DISPATCH_MAX_CUSTOMERS_PER_TRIP = integer("dispatch.max_customers_per_trip", 2, 1, 20)`; `AssignmentCheck` nhận `SettingsApi`, truyền `settings.get(companyId, …)`; thêm câu `"Số khách trên chuyến vượt mức cho phép"` vào `MESSAGES` (dùng `Map.ofEntries`); nhãn cùng câu ở `statuses.ts`.
- [ ] Chạy cả `Trip*IT` trên CI: ca cũ ghép từ 3 khách sẽ phải xác nhận thêm cảnh báo. Commit `feat(dispatch): DSP-02 cảnh báo quá số khách (BR-09)`.

## P19-T06 · Bắt buộc người bốc xếp khi nhập bù — nhánh `feat/DSP-06-handled-by`

Máy chủ đã từ chối `STOP_WORK_STARTED` thiếu `handledBy`. Lỗ hổng: nhập bù có thể **bỏ hẳn mốc bắt đầu**, khi đó `BillableFactsCalculator` gán `WAREHOUSE`.

**Files**
- Modify: `execution/domain/BackfillPolicy.java`, `execution/application/BackfillEventsUseCase.java:140`, `dispatch/backfillForm.ts`, `dispatch/BackfillDialog.tsx`, `dispatch/vi.ts`
- Test: `execution/domain/BackfillPolicyTest.java`, `execution/BackfillIT.java`, `dispatch/backfill.test.tsx`

- [ ] Test đỏ `BR18_backfillRequiresHandledBy`: có `TASK_COMPLETED` hoặc `TASK_ISSUE_REPORTED` ở một điểm mà không có `STOP_WORK_STARTED` kèm `handledBy` của điểm đó, và điểm chưa có `handledBy` trên máy chủ → vi phạm `HANDLED_BY_REQUIRED` ở trường `events`. Điểm chỉ `TASK_FAILED` hoặc bỏ qua → không vi phạm.
- [ ] `Entry` thêm `@Nullable UUID stopId, @Nullable String handledBy`; `check` thêm `Set<UUID> stopsWithHandledBy` (lấy từ chuyến trong use case).
- [ ] Web: `handledBy` của `StopEntry` cho phép `''`, `EMPTY_STOP.handledBy = ''`; điểm có việc đã nhập giờ kết quả mà chưa chọn người bốc xếp hoặc giờ bắt đầu thì `complete` là `false` và hiện lỗi dưới ô. Không điền sẵn.
- [ ] Ứng dụng tài xế giữ mặc định `DRIVER` (không sửa). Commit `feat(execution): DSP-06 nhập bù phải chọn người bốc xếp (BR-18)`.

## P19-T05a · Ngày nghiệp vụ: xếp kỳ và "qua đêm" — nhánh `feat/RPT-01-business-day`

**Files**
- Modify: `shared/BusinessTime.java`, `settings/SettingKey.java`, `settings/domain/SettingValidator.java`, seed, kiểm thử đếm khoá (25)
- Modify: `execution/domain/BillableFactsCalculator.java` và nơi gọi (Grep `BillableFactsCalculator.calculate`); `settlement/domain/PeriodAssigner.java`, `settlement/application/SettlementLineMaterializer.java:131`
- Test: `shared/BusinessTimeTest.java` (mới), `BillableFactsCalculatorTest`, test của `PeriodAssigner`, `SettingValidatorTest`

**Interfaces:** `static LocalDate BusinessTime.businessDate(Instant at, LocalTime cutoff)`.

- [ ] Test đỏ: `03:59` thuộc hôm trước, `04:00` thuộc hôm nay; `BR23_nightShiftTripBelongsToStartDay`; `BR23_lastNightOfMonthStaysInPeriod` (giao 01:30 ngày 01/01 → kỳ tháng 12); chuyến 17:00 → 01:30 = 0 lần qua đêm, 17:00 → 05:00 = 1; kỳ đã chốt vẫn đẩy sang kỳ kế (`late_entry`).
- [ ] Hàm:

```java
public static LocalDate businessDate(Instant at, LocalTime cutoff) {
    return at.atZone(BUSINESS_ZONE)
            .minusHours(cutoff.getHour())
            .minusMinutes(cutoff.getMinute())
            .toLocalDate();
}
```

- [ ] Khoá `BUSINESS_DAY_CUTOFF_TIME` kiểu `STRING`, mặc định `"04:00"`; validator bắt `^([01]\d|2[0-3]):[0-5]\d$`, lỗi `INVALID_TIME` (thêm test).
- [ ] `overnights` = `DAYS.between(businessDate(from, cutoff), businessDate(to, cutoff))`; `calculate` và `PeriodAssigner.assign` nhận thêm `LocalTime cutoff`, nơi gọi đọc từ `SettingsApi`.
- [ ] Dữ kiện đã phát và dòng bảng kê đã chốt không tính lại. Commit `feat(settlement): RPT-01 ngày nghiệp vụ cắt lúc 04:00 (BR-23)`.

## P19-T05b · Ngày nghiệp vụ trong báo cáo — nhánh `feat/RPT-03-business-day`

**Files**
- Create: `db/migration/V202612141200__reporting_business_date_cutoff.sql`
- Modify: `reporting/application/{KpiReportUseCase,OperationsReportUseCase,ExportReportUseCase}.java` (`today` = `businessDate(clock.instant(), cutoff)`)
- Test: `reporting/ReportingViewsIT.java`, `reporting/ReportApiIT.java`

- [ ] IT đỏ: chuyến hoàn thành 01:30 ngày N nằm ở ngày N−1; đọc bằng `tms_readonly` vẫn được.
- [ ] Migration tạo hàm, rồi `create or replace view` cho các view có ngày (`V202612121000…` dòng 16, 54, 111, 138, 188, 217, 240), thay `(x at time zone 'Asia/Ho_Chi_Minh')::date` bằng `reporting.business_date(<company_id>, x)`:

```sql
-- security definer: hàm trong view chạy bằng quyền người đọc, mà tms_readonly không đọc được settings
create function reporting.business_date(p_company uuid, p_at timestamptz) returns date
language sql stable security definer set search_path = '' as $$
  select ((p_at at time zone 'Asia/Ho_Chi_Minh')
          - coalesce((select (s.value #>> '{}')::interval from settings.settings s
                       where s.company_id = p_company and s.key = 'business_day.cutoff_time'),
                     interval '4 hours'))::date
$$;
```

- [ ] Đo `ops/perf` chưa chạy được tại máy; nếu báo cáo chậm trên CI/staging, thay hàm bằng join trong view.
- [ ] Commit `feat(reporting): RPT-03 báo cáo theo ngày nghiệp vụ (Đ-48)`.

---

## Kết thúc phase

- [ ] Mọi PR merge, CI xanh.
- [ ] `docs/plan/README.md`: P19 = XONG; `CLAUDE.md` § Current state.
- [ ] Bỏ dòng "Chưa hiện thực (P19…)" ở Đ-48, chỉ còn phần `shift.types` (P26).
