# P01 · Nền tảng `shared`, ranh giới phân hệ, outbox, cache, nhật ký thao tác

> Đợt 0 · Chức năng: PLT-04 (phần ghi nhật ký) · BR-30 · Cần xong trước: P00 · Nhánh gợi ý: `chore/P01-*`, `feat/PLT-04-audit-log`

## Mục tiêu

Dựng mọi cơ chế dùng chung mà mọi phân hệ sau sẽ dựa vào, và bật các kiểm tra tự động (Modulith, ArchUnit) **trước** khi viết nghiệp vụ, để lỗi ranh giới bị chặn ngay từ PR đầu tiên.

## Đọc trước (bắt buộc)

- `docs/01-kien-truc.md` toàn bộ, đặc biệt § Nguyên tắc kiến trúc, § Danh sách phân hệ (bảng "Được gọi trực tiếp"), § Cấu trúc bên trong một phân hệ, § Việc chạy nền
- `docs/adr/ADR-01`, `ADR-03`, `ADR-04`, `ADR-14`, `ADR-20`, `ADR-22`, `ADR-24`
- `docs/bao-cao-cong-nghe.md` § 2.7 (Redis: khoá cache, danh sách được/không được cache), § 5 (các cơ chế dùng chung)
- `docs/03-co-so-du-lieu.md` § Quy ước, § Nhật ký thao tác (`audit`), § Các bảng còn lại (bảng thư viện nằm ở schema `shared`), § Quyền cơ sở dữ liệu, § Migration
- `docs/dinh-chinh-dac-ta.md` Đ-13 (DDL `shared.companies`, `shared.branches`), Đ-05 (`shared.idempotency_keys`, `shared.export_jobs`, `shared.code_counters`), Đ-09, Đ-27 (`code_counters`), Đ-28
- `docs/04-api-su-kien.md` § Quy ước API, § Mã lỗi, § Sự kiện nghiệp vụ (đoạn "Cách phát và nhận")
- `docs/09-quy-chuan-phat-trien.md` § Chiến lược kiểm thử (dòng Kiến trúc, Phân hệ và sự kiện)
- `docs/07-bao-mat.md` § Bảo mật ứng dụng (log không chứa dữ liệu cá nhân, lỗi 500 chỉ trả `requestId`)

## Task

### P01-T01 · 14 phân hệ và kiểm tra kiến trúc

- Tạo 14 package `vn.anlogistics.tms.<module>` đúng tên ở tab 1 (lưu ý `order` là tên package, schema là `ordering`), mỗi package có `package-info.java` với `@ApplicationModule` (khai báo `allowedDependencies` khớp cột "Được gọi trực tiếp" của tab 1) và `@NullMarked`. Tạo `shared/events/<module>/` cho từng phân hệ có phát sự kiện.
- `ModularityTests`: `ApplicationModules.of(TmsApplication.class).verify()`.
- `ArchitectureRules` (ArchUnit): `domain/` không import `org.springframework..`; cấm `Instant.now()`, `LocalDateTime.now()`, `LocalDate.now()`, `ZonedDateTime.now()`, `OffsetDateTime.now()`, `System.currentTimeMillis()` ngoài lớp cấu hình `Clock`; cấm `@PreAuthorize`/`@Secured`; `@Transactional` chỉ trong `..application..`; cấm `lombok..`; record trong `shared.events.<m>` chỉ được khởi tạo bởi lớp trong `vn.anlogistics.tms.<m>..` (ADR-24); không lớp nào ngoài phân hệ truy cập package con `web/application/domain/infrastructure` của phân hệ khác.
- Quy tắc "mỗi use case đúng một đánh dấu quyền" để sang P02-T03 (cần annotation trước).
- Kiểm thử: cả hai bộ xanh trên khung rỗng; thêm một lớp vi phạm cố ý trong test fixture để chứng minh luật bắt được (rồi bỏ).

### P01-T02 · Migration nền và hạ tầng kiểm thử tích hợp

- Migration `V{yyyyMMddHHmm}__shared_create_schemas.sql`: tạo 14 schema, extension `postgis`, `pg_trgm`; `GRANT` theo tab 3 § Quyền cơ sở dữ liệu với `ALTER DEFAULT PRIVILEGES` để bảng mới tự có quyền đúng cho `tms_app`/`tms_readonly`.
- `shared.companies`, `shared.branches` theo Đ-13; dữ liệu khởi tạo một công ty, một chi nhánh (`R__`, chỉ thêm khi chưa có).
- Lớp nền `IntegrationTestBase`: PostGIS `postgis/postgis:18-3.6`, Redis, RustFS (Đ-30) (container dùng lại giữa các lớp), `ddl-auto=validate`, chạy Flyway bằng vai trò owner và ứng dụng bằng `tms_app` để kiểm luôn quyền DB.
- Kiểm thử: `MigrationIT` chạy toàn bộ migration trên DB trống; `tms_app` không tạo được bảng.

### P01-T03 · Lõi `shared`: ID, thời gian, lỗi, truy vết, OpenAPI

- `IdGenerator` (UUIDv7, ADR-14), bean `Clock` (UTC), hằng `BUSINESS_ZONE = Asia/Ho_Chi_Minh`.
- `BusinessRuleViolation(code, details)` + danh mục mã lỗi ở tab 4 § Mã lỗi; `@RestControllerAdvice` trả RFC 9457 `{type,title,status,detail,code,errors[],requestId}`; 500 chỉ trả `requestId`; xử lý `OptimisticLockException` → 409 `VERSION_CONFLICT`, JSON sai → 400 `MALFORMED_REQUEST`, Bean Validation → 422 `VALIDATION_FAILED` kèm `errors[]`.
- Jackson `FAIL_ON_UNKNOWN_PROPERTIES = true`; bộ lọc `X-Request-Id` (sinh nếu thiếu, đưa vào MDC và header phản hồi).
- Log JSON; bộ che số điện thoại (`+84****5678`); kiểm thử chứng minh log không chứa số điện thoại đầy đủ.
- `Actor` (userId, companyId, roles; `Actor.system()`), `CompanyContext`, khung `AccessScope` (chưa có điều kiện cụ thể).
- springdoc + `OpenApiExportIT` ghi `api/openapi.yaml`; bật bước CI so `git diff --exit-code api/openapi.yaml` và oasdiff (P00-T04).

### P01-T04 · Mã hiển thị và chống gửi trùng

- `CodeGenerator` trên `shared.code_counters` (Đ-27): `DH-yymm-nnnnn`, `CX-yymm-nnnnn`, đếm lại theo tháng giờ Việt Nam, an toàn khi nhiều giao dịch song song (khoá dòng).
- Bộ lọc `Idempotency-Key` cho `POST` tạo mới + `shared.idempotency_keys` (24 giờ): cùng khoá cùng người trả lại đúng phản hồi cũ; khác thân yêu cầu với cùng khoá → 422.
- Kiểm thử: 50 luồng song song không trùng mã; sang tháng mới đếm lại từ 1; gửi trùng khoá trả kết quả cũ.

### P01-T05 · Sự kiện qua outbox

- Cấu hình Spring Modulith event publication JDBC, bảng `event_publication` trong schema `shared` (tab 3 § Các bảng còn lại); listener `@ApplicationModuleListener`.
- Việc phát lại sự kiện lỗi/treo mỗi 1 phút, tối đa 10 lần, sau đó ghi số đo để cảnh báo (tab 4 § Sự kiện nghiệp vụ, bước 4); dọn bản ghi hoàn tất > 30 ngày để sang P17.
- Quy ước record sự kiện: `eventId`, `occurredAt`, `companyId`, ID liên quan; sự kiện mang dữ liệu đầy đủ có `schemaVersion` (tab 4). Mỗi record có Javadoc một dòng trỏ tới dòng tương ứng ở tab 4.
- Kiểm thử bằng Scenario API: sự kiện được ghi cùng giao dịch, rollback thì không phát; listener lỗi rồi phát lại thì xử lý đúng một lần (mẫu idempotent dùng lại cho mọi listener sau).

### P01-T06 · Redis cache và việc chạy nền

- `RedisCacheManager` (Lettuce), `transactionAware()`, khoá `tms:{env}:cache:{name}::{companyId}:{key}` (danh mục toàn hệ thống dùng `global`) theo ADR-20; `CacheErrorHandler` ghi log và đọc thẳng PostgreSQL khi Redis lỗi.
- ShedLock (bảng `shared.shedlock`) + `@Scheduled`; virtual threads bật; Actuator chỉ mở `/actuator/health`.
- Kiểm thử: dừng container Redis giữa chừng, use case có cache vẫn trả đúng; ShedLock chặn chạy trùng giữa hai context.

### P01-T07 · Nhật ký thao tác (PLT-04, BR-30)

- `audit.audit_log` theo DDL tab 3; trigger chặn `UPDATE`/`DELETE`; `tms_app` chỉ `SELECT, INSERT` (tab 3 § Quyền cơ sở dữ liệu).
- Kiểu `AuditRecord(action, entityType, entityId, before, after, reason)` ở `shared`; `audit` nhận bằng `@EventListener` **đồng bộ**, ghi trong **cùng giao dịch** (báo cáo công nghệ § 5). Ghi `requestId`, `actor_roles` (`{SYSTEM}` cho việc nền).
- Kiểm thử: `BR30_auditWriteFailureRollsBackChange`, `BR30_updateAuditLogRejectedByDatabase`, `BR30_deleteAuditLogRejectedByDatabase`, `BR30_recordsBeforeAndAfter`.
- Endpoint `GET /audit-log` cần Casbin nên làm ở P02-T06.

### P01-T08 · Thử thư viện Web Push (ADR-16)

- Theo § Tiêu chí chọn của `docs/adr/ADR-16-thu-vien-web-push.md`: dựng thử từng ứng viên trên Java 25 với VAPID, gửi tới một trình duyệt thật (Chrome và Safari iOS đã cài PWA nếu có máy). Ghi kết quả vào § Kết quả của ADR-16 theo quy trình `docs/adr/README.md` và ghim phiên bản; **chủ dự án duyệt** trước khi đổi trạng thái ADR.
- Mã thử để ở nhánh riêng, không merge vào `backend/`.

## Tiêu chí ra phase

- [ ] Modulith verify, ArchUnit, Spotless, JaCoCo chạy trong `./mvnw verify` và xanh.
- [ ] `api/openapi.yaml` được sinh và CI chặn khi lệch.
- [ ] BR-30 có ca đúng và ca vi phạm, xanh.
- [ ] Tắt Redis, các kiểm thử tích hợp vẫn xanh.

## Điểm chặn / câu hỏi

- ADR-16 cần chủ dự án duyệt kết quả thử (chặn P09-T04, không chặn phase này).
