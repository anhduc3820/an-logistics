# P05 · Danh mục và đội xe (máy chủ), dữ liệu giả lập ban đầu

> Đợt 1 · Chức năng: MDM-01…MDM-07 · BR liên quan: BR-08 (hàm hạng GPLX), BR-23 (hàm tính kỳ) · Cần xong trước: P04 · Nhánh gợi ý: `feat/MDM-0x-*`

## Mục tiêu

Có đủ danh mục mà đơn hàng và điều phối cần: loại xe, khách hàng và bên gửi/nhận (kèm yêu cầu bằng chứng), hợp đồng (kèm quy tắc kỳ), địa điểm (toạ độ, bán kính), nhà xe thuê ngoài, xe, tài xế, giấy tờ, ngày nghỉ. Kèm `ops/seed` để mọi phase sau có dữ liệu demo.

## Đọc trước (bắt buộc)

- `docs/dinh-chinh-dac-ta.md` Đ-14 toàn bộ (vì sao hạng GPLX xét theo khối lượng, DDL `masterdata`, DDL `fleet`, `fleet` được gọi `identity` chỉ đọc), Đ-16 (ngày nghỉ), Đ-05 (`fleet.compliance_documents`)
- `docs/02-nghiep-vu.md` § Thuật ngữ (VehicleType, Customer, Party, Location, Contract, Carrier, Vehicle, Driver, ComplianceDocument, DriverLeave), BR-07, BR-08, BR-12, BR-21, BR-23 (để biết dữ liệu nào phải có sẵn)
- `docs/04-api-su-kien.md` § Danh mục và đội xe
- `docs/bao-cao-cong-nghe.md` § 4.2 (MDM-01…07), § 5 (`FileStorage`)
- `docs/06-tich-hop-ben-ngoai.md` § Tìm địa chỉ; `docs/adr/ADR-15-tim-dia-chi-qua-may-chu.md`
- `docs/07-bao-mat.md` § Dữ liệu cá nhân (họ tên, số điện thoại chỉ ở `identity.users`; xem hồ sơ tài xế ghi `PERSONAL_DATA_VIEWED`)
- `docs/03-co-so-du-lieu.md` § Chỉ mục cần có ngay từ đầu (GiST `locations.geo`, `compliance_documents (expires_on)`)
- `docs/09-quy-chuan-phat-trien.md` § Dữ liệu giả lập

## Task

### P05-T01 · MDM-01 loại xe (`masterdata`)

- `masterdata.vehicle_types` theo Đ-14; `/vehicle-types`: `GET` (`masterdata.read`), `POST, PUT` (`fleet.write`); lưu trữ bằng `archived_at`.
- Kiểm thử: giá trị âm, kiểu thùng không hợp lệ bị từ chối; `version` lệch → 409.

### P05-T02 · MDM-04 khách hàng và bên gửi/nhận

- `masterdata.customers` (yêu cầu bằng chứng, yêu cầu chứng từ gốc, cờ không ghép chung), `masterdata.parties`; `/customers`, `/customers/{id}/parties` (đọc `masterdata.read`, ghi `masterdata.write`); tìm kiếm `pg_trgm`.
- `MasterdataApi` công khai các hàm đọc mà `order`, `dispatch`, `fleet`, `settlement` sẽ cần (chỉ những gì bảng phụ thuộc tab 1 cho phép; thêm dần ở phase dùng tới).
- Kiểm thử: giá trị mặc định của yêu cầu bằng chứng; bên gửi/nhận luôn thuộc đúng một khách.

### P05-T03 · MDM-05 hợp đồng và `PeriodCalculator`

- `masterdata.contracts` (kỳ bảng kê, quy tắc xếp kỳ, mẫu bảng kê; file hợp đồng lên S3 qua `FileStorage`); `/contracts` (ghi: `contract.write`).
- `PeriodCalculator` thuần Java trong `domain/`: kỳ tuần, nửa tháng, tháng có ngày cắt, theo `Asia/Ho_Chi_Minh`; trả 3 kỳ kế tiếp cho biểu mẫu xem trước.
- Kiểm thử jqwik: các kỳ liên tiếp không hở, không chồng; ngày cắt 26 → kỳ kết thúc 25; tháng 2 năm nhuận.

### P05-T04 · MDM-06 địa điểm và tìm địa chỉ

- `masterdata.locations` (`geography(Point,4326)`, bán kính, giờ nhận hàng), Hibernate Spatial, chỉ mục GiST; `/locations` (đọc `masterdata.read`, ghi `masterdata.write`).
- `GeocodingProvider` interface + `FakeGeocodingProvider` (cho kiểm thử và `local`); Resilience4j (hết giờ, ngắt mạch); cache Redis `geocode` với TTL theo điều khoản nhà cung cấp (thêm tên và TTL vào `CacheConfig.TTL`, P01-T06: cache chưa khai báo bị từ chối); `GET /geocode?q=` (`order.write`, tối thiểu 3 ký tự).
- Adapter thật làm khi ADR-15 chọn xong nhà cung cấp; kiểm thử bằng WireMock: 5xx, hết giờ, bị giới hạn gọi.

### P05-T05 · MDM-07 nhà xe thuê ngoài

- `masterdata.carriers`, `carrier_vehicles`, `carrier_drivers`; `/carriers` (ghi: `carrier.write`).

### P05-T06 · MDM-02 xe và giấy tờ (`fleet`)

- `FileStorage` trong `shared` (S3 thật / RustFS cục bộ, Đ-30): URL ký sẵn PUT và GET, kiểm checksum và kiểu file thật (magic bytes; chỉ JPEG/PNG/PDF, tab 7).
- `fleet.vehicles` (kind `TRUCK`/`TRACTOR`/`TRAILER`, chuẩn hoá biển số, trùng → 409 `DUPLICATE`), `fleet.compliance_document_types` (`R__` chỉ thêm khi chưa có), `fleet.compliance_documents` (xe hoặc tài xế, `expires_on`, `blocks_assignment`).
- `/vehicles`, `/vehicles/{id}/documents`, `/compliance-document-types` (đọc `fleet.read`, ghi `fleet.write`); `POST /vehicles/{id}/availability` (`fleet.status`).

### P05-T07 · MDM-03 tài xế, GPLX, ngày nghỉ, quy tắc hạng

- `fleet.drivers` liên kết 1–1 `identity.users`; họ tên, số điện thoại đọc qua `IdentityApi` (chỉ đọc, Đ-14), không chép sang `fleet`. Xem hồ sơ tài xế ghi `PERSONAL_DATA_VIEWED`.
- `/drivers`, `/drivers/{id}/documents` (đọc `fleet.read`, ghi `fleet.write`); GPLX là `compliance_documents`; `fleet.driver_leaves` (khoảng ngày) và `/drivers/{id}/leaves` (ghi: `fleet.status`).
- `fleet.license_class_rules` (`R__` ghi đè) và hàm thuần `LicenseClassMatcher` trong `fleet/domain`: khớp loại xe, khối lượng theo đúng cơ sở của quy tắc (khối lượng toàn bộ cho bằng luật 2024, trọng tải cho bằng cũ), cho phép kéo rơ-moóc; xe thiếu số liệu khối lượng → `MISSING_VEHICLE_WEIGHT`. Trả "hạng cần có" cho từng xe.
- `FleetApi` công khai hàm kiểm điều kiện mà P10 dùng.
- Kiểm thử: `BR08_licenseMatchesByGrossWeightFor2024Classes`, `BR08_licenseMatchesByPayloadForLegacyClasses`, `BR08_blocksMissingVehicleWeight`, `BR08_trailerRequiresTowingClass` (ca đúng và ca vi phạm cho mỗi ý).

### P05-T08 · Dữ liệu giả lập và nhập dữ liệu ban đầu

- `ops/seed` (bản đầu): công ty, chi nhánh, tài khoản cho 5 vai trò, 5 loại xe, 30 xe, 60 tài xế, 40 khách hàng, 300 địa điểm quanh TP.HCM; không dùng tên hay số điện thoại người thật (tab 9 § Dữ liệu giả lập). Các phase sau mở rộng script này; chế độ `--days=365` làm ở P17.
- Nhập từ Excel của khách: **chặn** cho tới khi có file mẫu thật (xem dưới). Khi có: lệnh nhập chạy qua đúng use case (có kiểm tra, có nhật ký), báo lỗi theo dòng.

## Tiêu chí ra phase

- [x] Mọi endpoint ở tab 4 § Danh mục và đội xe đã viết kèm `@UseCaseEndpoint`, `version`/409 và thân kiểm thử trong `EndpointPermissionIT` (chờ CI chạy `*IT` và xuất `api/openapi.yaml`).
- [x] BR-08 (phần hạng GPLX) có ca đúng và vi phạm (`LicenseClassMatcherTest`); jqwik cho `PeriodCalculator` xanh (`PeriodCalculatorTest`).
- [x] `ops/seed` dựng được bộ dữ liệu demo idempotent trên `local` và `staging` (nhập Excel khách hàng còn chờ file mẫu thật).

## Điểm chặn / câu hỏi

- ADR-15: nhà cung cấp tìm địa chỉ (chặn adapter thật, không chặn phase).
- Dữ liệu `license_class_rules`: chỉ hạng C1 đã xác nhận; phải đối chiếu Luật 36/2024/QH15 Điều 57/89 trước khi phát hành. Ghi chú TODO-pháp-lý trong file `R__` và báo chủ dự án.
- Định dạng file Excel của khách (P05-T08).
