# P05 · Danh mục và đội xe (máy chủ), dữ liệu giả lập ban đầu – plan chi tiết

> **For agentic workers:** Làm từng task theo TDD (kiểm thử mang mã BR/jqwik viết trước, chạy đỏ, viết mã tối thiểu, chạy xanh). Mỗi task một nhánh/PR (~≤ 400 dòng không tính mã sinh). Đánh dấu `[x]` khi xong từng bước.

**Goal:** Dựng đủ API và miền nghiệp vụ máy chủ cho hai phân hệ `masterdata` (`MDM-01`, `MDM-04`, `MDM-05`, `MDM-06`, `MDM-07`) và `fleet` (`MDM-02`, `MDM-03`, `BR-08` phần hạng GPLX), bổ sung `FileStorage` trong `shared` (S3/RustFS), `PeriodCalculator` (jqwik, `BR-23`), `GeocodingProvider` + bản giả lập (`ADR-15`), và script `ops/seed` tạo bộ dữ liệu demo.

**Architecture:**
- `shared`: bổ sung `FileStorage` interface + `S3FileStorage` (AWS SDK S3 / RustFS cục bộ) và `LocalTempFileStorage` (cho unit/local test không có S3), hỗ trợ URL ký sẵn PUT/GET, kiểm SHA-256 và magic bytes (chỉ JPEG/PNG/PDF, tab 7).
- `masterdata`: sở hữu `vehicle_types`, `customers`, `parties`, `contracts`, `locations` (`geography(Point, 4326)`, GiST), `carriers`, `carrier_vehicles`, `carrier_drivers`; công khai `MasterdataApi` (hàm đọc cho `fleet`, `order`, `dispatch`, `settlement`); `PeriodCalculator` thuần Java trong `masterdata.domain` (không Spring); `GeocodingProvider` + `FakeGeocodingProvider` + Resilience4j + cache Redis `geocode`.
- `fleet`: sở hữu `vehicles`, `drivers`, `driver_leaves`, `compliance_document_types`, `compliance_documents`, `license_class_rules`; gọi `IdentityApi` **chỉ đọc** (họ tên, SĐT, trạng thái tài khoản — Đ-14) và `MasterdataApi` (`vehicle_types`); ghi `AuditActions.PERSONAL_DATA_VIEWED` khi xem hồ sơ tài xế; `LicenseClassMatcher` thuần Java trong `fleet.domain` (`BR-08`); công khai `FleetApi`.
- `ops/seed`: script idempotent dựng công ty, chi nhánh, 5 tài khoản đại diện 5 vai trò, 5 loại xe, 30 xe, 60 tài xế, 40 khách hàng, 300 địa điểm quanh TP.HCM (không dùng dữ liệu cá nhân thật).

**Tech Stack:** Spring Boot 4.1.3, Hibernate Spatial / PostGIS 3.6 (`geography(Point,4326)`), `pg_trgm`, AWS SDK S3 v2 (`software.amazon.awssdk:s3`), Resilience4j (`resilience4j-spring-boot4`, đã ghim trong `dependencyManagement`), Spring Cache + Redis (`vehicle-types`, `compliance-doc-types`, `customer-proof-rules`, `license-class-rules`, `geocode`), jqwik 1.10.2, Testcontainers (PostGIS + Redis + RustFS).

## Global Constraints

- Bảng phụ thuộc tab 1 / Đ-14: `masterdata` chỉ gọi `shared`, `settings`; `fleet` chỉ gọi `shared`, `settings`, `masterdata`, `identity` (chỉ đọc). Không JOIN xuyên schema, không khoá ngoại xuyên schema.
- Mọi use case có đúng một đánh dấu (`@RequiresPermission`, `@AuthenticatedOnly`, `@PublicEndpoint`, `@SystemOnly`); mọi controller method mang `@UseCaseEndpoint`.
- `domain/` không import Spring; coverage `domain/` ≥ 90% (JaCoCo); thời gian từ `Clock`, ngày nghiệp vụ `Asia/Ho_Chi_Minh`.
- Không ghi SĐT/toạ độ vào log; không cache dữ liệu cá nhân vào Redis (ADR-20).
- Mọi bảng danh mục dùng `archived_at` (không xoá), khoá lạc quan `version` → `409 VERSION_CONFLICT`, ghi `AuditRecord` (BR-30).
- Migration mới `V{yyyyMMddHHmm}__{schema}_{mô_tả}.sql`; `R__` loại ghi đè cho `fleet.license_class_rules`, `R__zz_` loại `on conflict do nothing` cho `fleet.compliance_document_types`.

---

## Căn cứ

| Nội dung | Nguồn |
| --- | --- |
| DDL `masterdata.*`, `fleet.*`, `license_class_rules`, `fleet` gọi `identity` chỉ đọc | `docs/dinh-chinh-dac-ta.md:606-820` (Đ-14) |
| DDL `fleet.compliance_documents`, `driver_leaves` | `docs/dinh-chinh-dac-ta.md:341-354` (Đ-05), Đ-16 |
| Danh mục endpoint `MDM-01…07` và quyền tương ứng | `docs/04-api-su-kien.md:78-94` |
| Kỹ thuật `MDM-01…07`, `FileStorage`, cache Redis | `docs/bao-cao-cong-nghe.md:169-178,342-353,413` |
| `GeocodingProvider` + Resilience4j + cache `geocode` | `docs/06-tich-hop-ben-ngoai.md:42-55`; `docs/adr/ADR-15-tim-dia-chi-qua-may-chu.md:14-43` |
| Xem hồ sơ tài xế ghi `PERSONAL_DATA_VIEWED`; chỉ nhận JPEG/PNG/PDF kiểm magic bytes | `docs/07-bao-mat.md:81-82,96,107` |
| Chỉ mục GiST `locations.geo`, `compliance_documents (expires_on)` | `docs/03-co-so-du-lieu.md:372,374` |
| Dữ liệu giả lập `ops/seed` | `docs/09-quy-chuan-phat-trien.md` § Dữ liệu giả lập |

---

## Lệch / Lưu ý cần chú ý khi triển khai

1. **Đồng bộ enum `SettingKey` với Đ-14 (sửa nhẹ ở P05-T03):**
   - Đ-14 dòng 702 & 707 quy định `period_type in ('WEEK','SEMI_MONTH','MONTH')` và `assignment_rule in ('LAST_DELIVERY_DONE','FIRST_PICKUP_DONE','PAPERWORK_RECEIVED')`.
   - Trong `SettingKey.java` (P04-T04), cần cập nhật `allowedValues` của `SETTLEMENT_DEFAULT_PERIOD_TYPE` (`SEMI_MONTH` thay `HALF_MONTH`) và `SETTLEMENT_DEFAULT_ASSIGNMENT_RULE` (`FIRST_PICKUP_DONE`, `PAPERWORK_RECEIVED`) cho khớp 100% Đ-14.
2. **Các điểm chặn ngoài mã nguồn (không chặn phase, theo `docs/plan/P05-danh-muc-doi-xe.md`):**
   - **ADR-15 (nhà cung cấp tìm địa chỉ):** cài đầy đủ `GeocodingProvider`, `FakeGeocodingProvider`, Resilience4j, cache `geocode` và `GET /geocode?q=`; adapter thật chờ kết quả thử 50 địa chỉ ở M1.
   - **Dữ liệu `fleet.license_class_rules`:** chèn bộ quy tắc đầy đủ các hạng phổ biến (`B`, `C1`, `C`, `BE`, `C1E`, `CE` theo `LAW_2024`; `B2`, `C`, `FB2`, `FC` theo `LEGACY_2017`) kèm ghi chú `TODO-pháp-lý` yêu cầu đối chiếu nguyên văn Điều 57 & 89 Luật 36/2024/QH15 trước khi phát hành.
   - **Nhập Excel của khách (P05-T08):** giữ trạng thái `CHẶN` cho phần import Excel cho tới khi có file mẫu thật; hoàn thiện đầy đủ `ops/seed` bản đầu.

---

## Kế hoạch từng task (TDD)

### P05-T01 · MDM-01 loại xe (`masterdata`)
Nhánh: `feat/MDM-01-vehicle-types`
- [ ] Migration `masterdata.vehicle_types` theo Đ-14 (kiểu thùng, tải trọng, khối lượng toàn bộ, thể tích, pallet, kích thước lọt lòng, thiết bị).
- [ ] Domain validation (`VehicleKind`, `BodyType`, từ chối giá trị âm, kiểm tra loại thùng hợp lệ).
- [ ] CRUD `GET/POST/PUT /api/v1/vehicle-types` (đọc `masterdata.read`, ghi `fleet.write`), cache Redis `vehicle-types` (1h), khoá lạc quan `version` → 409, `AuditRecord`.
- [ ] Kiểm thử đơn vị domain + kiểm thử quyền.

### P05-T02 · MDM-04 khách hàng và bên gửi/nhận
Nhánh: `feat/MDM-04-customers-parties`
- [ ] Migration `masterdata.customers`, `masterdata.parties` + extension `pg_trgm` + chỉ mục tìm kiếm theo mã/tên.
- [ ] `GET/POST/PUT /api/v1/customers`, `GET/POST/PUT /api/v1/customers/{id}/parties` (đọc `masterdata.read`, ghi `masterdata.write`), cache `customer-proof-rules` (1h).
- [ ] `MasterdataApi` công khai hàm đọc loại xe và quy tắc bằng chứng/chứng từ khách hàng.
- [ ] Kiểm thử giá trị mặc định yêu cầu bằng chứng; bên gửi/nhận thuộc đúng khách hàng.

### P05-T03 · MDM-05 hợp đồng và `PeriodCalculator` (BR-23)
Nhánh: `feat/MDM-05-contracts-periods`
- [ ] Migration `masterdata.contracts` theo Đ-14; đồng bộ enum `SettingKey` với `SEMI_MONTH` và `FIRST_PICKUP_DONE`/`PAPERWORK_RECEIVED`.
- [ ] `PeriodCalculator` thuần Java trong `masterdata.domain` (tuần, nửa tháng `1–15` / `16–cuối tháng`, tháng theo `period_anchor_day` 1–28, múi giờ `Asia/Ho_Chi_Minh`); trả 3 kỳ kế tiếp.
- [ ] Kiểm thử **jqwik**: các kỳ liên tiếp không hở, không chồng; ngày cắt 26 → kết thúc 25; tháng 2 năm nhuận (28/29).
- [ ] `GET/POST/PUT /api/v1/contracts` (đọc `masterdata.read`, ghi `contract.write`).

### P05-T04 · MDM-06 địa điểm và tìm địa chỉ (ADR-15)
Nhánh: `feat/MDM-06-locations-geocode`
- [ ] Thêm `resilience4j-spring-boot4` vào `backend/pom.xml` (đã ghim sẵn trong `dependencyManagement`).
- [ ] Migration `masterdata.locations` (`geography(Point,4326)`, `geofence_radius_m` 20..2000, `receiving_hours` JSONB, chỉ mục GiST `ix_locations_geo`).
- [ ] `GET/POST/PUT /api/v1/locations` (đọc `masterdata.read`, ghi `masterdata.write`).
- [ ] `GeocodingProvider` + `FakeGeocodingProvider` + Resilience4j (`TimeLimiter`, `CircuitBreaker`, `Retry`) + thêm cache `geocode` vào `CacheConfig.TTL` + `GET /api/v1/geocode?q=` (`order.write`, tối thiểu 3 ký tự).

### P05-T05 · MDM-07 nhà xe thuê ngoài
Nhánh: `feat/MDM-07-carriers`
- [ ] Migration `masterdata.carriers`, `masterdata.carrier_vehicles`, `masterdata.carrier_drivers` theo Đ-14.
- [ ] `GET/POST/PUT /api/v1/carriers` kèm quản lý xe/tài xế thường dùng (đọc `masterdata.read`, ghi `carrier.write`).

### P05-T06 · `FileStorage` (shared) & MDM-02 xe và giấy tờ (`fleet`)
Nhánh: `feat/MDM-02-fleet-vehicles`
- [ ] Thêm `software.amazon.awssdk:s3` (từ `awssdk` BOM đã có) và cài `FileStorage` trong `shared` (URL ký sẵn PUT/GET, kiểm SHA-256 + magic bytes JPEG/PNG/PDF, `S3FileStorage` + bản cục bộ cho test).
- [ ] Migration `fleet.vehicles`, `fleet.compliance_document_types`, `fleet.compliance_documents` (Đ-05, Đ-14) + chỉ mục `(expires_on)` + `R__zz_fleet_default_doc_types.sql` (7 loại giấy tờ Đ-14, chỉ thêm khi chưa có).
- [ ] Chuẩn hoá biển số trong `fleet.domain` (`PlateNormalizer`, trùng → 409 `DUPLICATE`).
- [ ] `/api/v1/vehicles`, `/api/v1/vehicles/{id}/documents`, `/api/v1/compliance-document-types` (`fleet.read` / `fleet.write`) và `POST /api/v1/vehicles/{id}/availability` (`fleet.status`).

### P05-T07 · MDM-03 tài xế, GPLX, ngày nghỉ, quy tắc hạng GPLX (BR-08)
Nhánh: `feat/MDM-03-drivers-license-rules`
- [ ] Bổ sung hàm đọc hồ sơ cơ bản người dùng (`fullName`, `phone`, `active`) vào `IdentityApi` (chỉ đọc, Đ-14).
- [ ] Migration `fleet.drivers`, `fleet.driver_leaves`, `fleet.license_class_rules` + `R__fleet_license_class_rules.sql` (ghi đè, có `TODO-pháp-lý`).
- [ ] `LicenseClassMatcher` thuần Java trong `fleet.domain` + 4 cặp kiểm thử BR-08:
  - `BR08_licenseMatchesByGrossWeightFor2024Classes`
  - `BR08_licenseMatchesByPayloadForLegacyClasses`
  - `BR08_blocksMissingVehicleWeight`
  - `BR08_trailerRequiresTowingClass`
- [ ] `/api/v1/drivers`, `/api/v1/drivers/{id}/documents` (`fleet.read` / `fleet.write`; xem chi tiết tài xế ghi `PERSONAL_DATA_VIEWED`), `/api/v1/drivers/{id}/leaves` (`fleet.read` / `fleet.status`).
- [ ] Công khai `FleetApi` cho P10.

### P05-T08 · `ops/seed`, kiểm thử quyền, OpenAPI và đóng phase P05
Nhánh: `chore/P05-seed-and-close`
- [ ] Viết `ops/seed` (idempotent): công ty, chi nhánh, 5 vai trò, 5 loại xe, 30 xe, 60 tài xế, 40 khách hàng, 300 địa điểm TP.HCM (tên & SĐT giả lập).
- [ ] Đủ thân yêu cầu cho mọi endpoint mới trong `EndpointPermissionIT` (5 vai trò), cập nhật `api/openapi.yaml`, `docs/plan/README.md`, `docs/plan/P05-danh-muc-doi-xe.md`.
