# Báo cáo lựa chọn công nghệ – giai đoạn 1

Ngày: 2026-11-26 · Căn cứ: bộ tài liệu phát triển (PDF 91 trang), [đính chính đặc tả](dinh-chinh-dac-ta.md) Đ-01…Đ-32, ADR-01…ADR-26 ([mục lục](11-adr.md))

Báo cáo trả lời hai câu hỏi:
1. Mỗi tầng của hệ thống dùng công nghệ gì, vì sao, và khi cần mở rộng thì đổi gì.
2. Mỗi chức năng trong 40 chức năng của giai đoạn 1 được giải quyết trong mã bằng công nghệ và kỹ thuật cụ thể nào.

---

## 1. Kết luận ngắn

- **Giữ nguyên lõi công nghệ của đặc tả.** Bộ lõi gồm Java 25 + Spring Boot 4.1 + Spring Modulith 2.1, PostgreSQL 18 + PostGIS 3.6, React 19 + Vite 8 + antd 6, PWA với Workbox và Dexie, một máy EC2 chạy Docker Compose. Bộ này đã cân bằng đúng giữa "một người vận hành được" và "mở rộng bằng cấu hình". Mình không tìm thấy lựa chọn nào tốt hơn đáng để đổi.
- **Build:**
  - Máy chủ dùng **Maven** (Spring Boot thuần, Maven Wrapper `./mvnw`) thay cho Gradle, theo quyết định của chủ dự án ([ADR-19](adr/ADR-19-maven-va-giao-dien-tinh.md), Đ-21).
  - Giao diện là **React build thành file tĩnh** bằng Vite (không render phía máy chủ), do Caddy phục vụ.
- **Ba thay đổi so với đặc tả**, đều theo quyết định của chủ dự án:
  1. **Phân quyền** bằng **jCasbin** (bản Java của Casbin) thay cho `@PreAuthorize("hasAuthority(...)")`. Spring Security vẫn lo **xác thực** (phiên, cookie, CSRF, khoá đăng nhập); Casbin lo **phân quyền** (ai được làm gì, trong công ty nào). Chính sách lưu ở PostgreSQL, đọc và ghi bằng adapter trên `JdbcClient`, chia sẻ giữa các máy chủ qua watcher Redis ([ADR-18](adr/ADR-18-phan-quyen-jcasbin.md), [ADR-21](adr/ADR-21-casbin-jdbc-va-watcher-redis.md), [ADR-25](adr/ADR-25-casbin-adapter-tu-viet-jdbcclient.md)).
  2. **Maven** thay Gradle (ADR-19).
  3. **Redis** làm cache và kênh tin giữa các máy chủ (ADR-20). Đây là thành phần hạ tầng duy nhất được thêm: một container ở mức A.
- **Bổ sung những lớp đặc tả chưa chọn**, đều là thư viện nhỏ chạy trong cùng tiến trình:
  - định tuyến giao diện, biểu đồ, kiểm tra kiến trúc;
  - sinh UUIDv7, sinh mã hiển thị;
  - cách ghi nhật ký thao tác trong cùng giao dịch.
- **Nguyên tắc xuyên suốt:**
  - Mọi trạng thái **cần bền** nằm trong PostgreSQL hoặc S3: phiên, khoá việc, sự kiện, bộ đếm giới hạn gọi, chính sách phân quyền. Nhờ vậy có thể chạy thêm máy chủ ứng dụng mà không phải viết lại.
  - Mỗi phân hệ chỉ gọi đúng các phân hệ trong bảng phụ thuộc đã rà soát ở Đ-24. Dữ liệu cần ở phân hệ khác thì được chép vào lúc xảy ra (ví dụ yêu cầu bằng chứng chép vào việc tại điểm), hoặc đi qua sự kiện.
  - **Redis** là cache chính và là kênh tin giữa các máy chủ (watcher của Casbin, tin SSE), theo [ADR-20](adr/ADR-20-redis-cache-va-kenh-tin.md). Redis không giữ dữ liệu cần bền: mất Redis thì hệ thống chậm hơn chứ không sai.
  - Không thêm message broker hay máy chủ phân quyền riêng cho tới khi số liệu vận hành cho thấy cần.

Phiên bản cụ thể của các thư viện mới được ghim ở **Đợt 0**, trong `backend/pom.xml` (khối `<properties>` và `<dependencyManagement>`) và `frontend/pnpm-lock.yaml`. Báo cáo này cố ý không ghi số phiên bản cho chúng, để tránh lệch với thời điểm thật sự khởi tạo dự án.

---

## 2. Công nghệ theo tầng

Ký hiệu cột "Nguồn": **ĐT** = đã có trong đặc tả; **Mới** = báo cáo này bổ sung.

### 2.1 Máy chủ

| Tầng | Công nghệ | Nguồn | Vì sao chọn | Khi mở rộng |
|---|---|---|---|---|
| Build | **Maven** + Maven Wrapper (`./mvnw`), kế thừa `spring-boot-starter-parent`, **một module** duy nhất (ranh giới phân hệ do Modulith giữ, không chia module Maven). Plugin: `spring-boot-maven-plugin`; Surefire (kiểm thử đơn vị, `*Test`); Failsafe (kiểm thử tích hợp, `*IT`, cần Docker); `spotless-maven-plugin` (palantir-java-format); `jacoco-maven-plugin` với quy tắc ≥ 90% dòng cho `**/domain/**` | **Mới (ADR-19)** | Mặc định của Spring Initializr và tài liệu Spring; một file `pom.xml` khai báo, ít "phép màu" hơn script Gradle; Dependabot và IDE hỗ trợ sẵn | Giữ nguyên; tách module Maven chỉ khi tách một phân hệ thành dịch vụ riêng |
| Ngôn ngữ, runtime | Java 25 (Corretto), virtual threads | ĐT | Hỗ trợ dài hạn; virtual threads phục vụ SSE và I/O chờ mà không phải lập trình bất đồng bộ | Giữ nguyên |
| Framework | Spring Boot 4.1, Spring MVC (không dùng WebFlux) | ĐT | Mô hình đồng bộ dễ đọc, dễ kiểm thử; virtual threads đủ cho SSE | Giữ nguyên |
| Chia phân hệ | Spring Modulith 2.1: `ApplicationModules.verify()`, `@ApplicationModuleTest` | ĐT | Ranh giới phân hệ được build kiểm tra tự động | Tách một phân hệ thành dịch vụ riêng khi cần |
| Kiểm tra kiến trúc bổ sung | ArchUnit | Mới | Modulith chỉ kiểm phụ thuộc giữa phân hệ. ArchUnit kiểm các quy tắc trong phân hệ: `domain/` không import Spring; mọi use case có đúng một trong bốn đánh dấu quyền (Đ-25); chỉ phân hệ chủ tạo và phát sự kiện thuộc `shared.events.<phân hệ>` (ADR-24); không gọi `Instant.now()` | Giữ nguyên |
| Ghi dữ liệu | Spring Data JPA (Hibernate 7), `@Version` cho khoá lạc quan | ĐT | Aggregate có máy trạng thái, khoá lạc quan sẵn có | Giữ nguyên |
| Đọc, báo cáo | `JdbcClient` + SQL viết tay, trả về `record` | ĐT | Truy vấn danh sách và báo cáo rõ ràng, kiểm soát được kế hoạch thực thi | Trỏ phân hệ `reporting` sang bản sao đọc |
| Dữ liệu vị trí trong JPA | Hibernate Spatial + JTS `Point` | Mới | Ghi cột `geography(Point,4326)` bằng entity; đọc và tính toán bằng SQL `ST_*` | Giữ nguyên |
| Migration | Flyway (`V{yyyyMMddHHmm}__…`, `R__` cho dữ liệu khởi tạo) | ĐT | Có phiên bản, chạy khi ứng dụng khởi động | Giữ nguyên |
| Sự kiện nghiệp vụ | Spring Modulith event publication (outbox trong `shared.event_publication`), `@ApplicationModuleListener`; record sự kiện giữa phân hệ nằm trong `shared.events.<phân hệ phát>` (ADR-24) | ĐT | Không mất sự kiện, không thêm hệ thống phải vận hành | Bật externalization sang Amazon SQS (`@Externalized`) khi có nơi nhận ngoài hệ thống |
| Việc chạy nền | `@Scheduled` + ShedLock (JDBC) | ĐT | Nhiều máy chủ thì mỗi việc vẫn chỉ chạy một nơi | Giữ nguyên |
| Hàng đợi xuất file | Bảng `shared.export_jobs` + worker `@Scheduled` lấy việc bằng `SELECT … FOR UPDATE SKIP LOCKED` | Mới | Xuất bảng kê lớn chạy nền mà không cần hàng đợi riêng | Chạy worker trên nhiều máy, nhờ `SKIP LOCKED` |
| Xác thực | Spring Security, `Argon2PasswordEncoder`, Spring Session JDBC, `CookieCsrfTokenRepository` | ĐT | Cookie HttpOnly, thu hồi phiên tức thì (ADR-07) | Thêm endpoint cấp token cho ứng dụng Android/iOS |
| **Phân quyền** | **jCasbin**, mô hình RBAC có miền (domain = `company_id`); **adapter tự viết trên `JdbcClient`** cho bảng `identity.casbin_rule`; **watcher Redis** | **Mới (ADR-18, ADR-21, ADR-25)** | Xem mục 3 | Đã sẵn cho nhiều máy chủ nhờ watcher Redis; bật Row-Level Security cho nhiều công ty (PTN-01) |
| Giới hạn số lần gọi | Bucket4j, bộ đếm lưu trong PostgreSQL | ĐT + Đ-13 | Không giữ trạng thái trong tiến trình | Giữ nguyên |
| Kiểm tra đầu vào | Jakarta Bean Validation; Jackson 3 với `FAIL_ON_UNKNOWN_PROPERTIES` | ĐT | Từ chối trường lạ, giới hạn độ dài | Giữ nguyên |
| Lỗi | `ProblemDetail` của Spring (RFC 9457), `@RestControllerAdvice`, `BusinessRuleViolation(code, details)` | ĐT | Mã lỗi ổn định cho giao diện | Giữ nguyên |
| Tài liệu API | springdoc-openapi (dòng hỗ trợ Spring Boot 4), thêm trường `x-permission` cho mỗi API. File `api/openapi.yaml` được sinh bởi kiểm thử tích hợp `OpenApiExportIT`: kiểm thử này gọi `/v3/api-docs.yaml` rồi ghi ra file, chạy trong `./mvnw verify`. Không dùng plugin Maven của springdoc (plugin đó phải khởi động ứng dụng riêng) | ĐT + Mới | `openapi.yaml` cho biết luôn API nào cần quyền gì; CI so file sinh ra với file trong repo | Giữ nguyên |
| Gọi dịch vụ ngoài | Spring `RestClient` + Resilience4j (retry, circuit breaker, rate limiter) | ĐT | Adapter có bản giả lập (tab 6) | Giữ nguyên |
| Lưu file | AWS SDK for Java v2: `S3Presigner` (PUT có checksum SHA-256), `HeadObject` | ĐT | Ảnh đi thẳng từ điện thoại lên S3, máy chủ không phải nhận ảnh | Giữ nguyên |
| Excel | Apache POI `SXSSFWorkbook` | ĐT | Xuất lượng lớn mà ít bộ nhớ | Giữ nguyên |
| PDF | Thymeleaf dựng HTML → thư viện chuyển HTML sang PDF (đề xuất openhtmltopdf, bản fork còn bảo trì), nhúng font có dấu tiếng Việt | ĐT (ADR-17) + đề xuất | Một mẫu HTML dùng cho cả bảng kê lẫn giấy vận tải (Đ-18). Chốt ở Đợt 6 khi có mẫu đã duyệt | Nếu mẫu cần CSS phức tạp thì dùng container Gotenberg (cần ADR mới) |
| Web Push | `dev.blanke.webpush` hoặc `zerodep-web-push-java`, bọc trong `PushSender` | ĐT (ADR-16) | Chọn ở Đợt 0 theo tình trạng bảo trì | Giữ nguyên |
| **Cache** | **Redis** qua Spring Cache + `RedisCacheManager` (Lettuce), xoá cache sau commit; danh sách cache ở mục 2.7 | **Mới (ADR-20)** | Một cache dùng chung cho mọi máy chủ, không phải xoá chéo; mất Redis thì đọc thẳng PostgreSQL | Mức C: Amazon ElastiCache, đổi `REDIS_URL` |
| Kênh tin giữa máy chủ | Redis pub/sub (`RedisMessageListenerContainer`): thay đổi chính sách Casbin, tin SSE | **Mới (ADR-20)** | Thay cho `LISTEN/NOTIFY` đã dự kiến ở tab 4 | Không đổi khi thêm máy chủ |
| Sinh ID | `uuid-creator` (UUIDv7) qua interface `IdGenerator` được tiêm vào | Mới | Domain tự sinh ID mà không phụ thuộc Hibernate; kiểm thử dùng bộ sinh cố định | Giữ nguyên |
| Mã hiển thị | Bảng `shared.code_counters(company_id, prefix, yymm, last_value)` + `INSERT … ON CONFLICT DO UPDATE … RETURNING` | Mới | Sequence của PostgreSQL không tự đếm lại theo tháng; cách này đếm lại được và an toàn khi ghi đồng thời | Giữ nguyên |
| Số điện thoại | libphonenumber, chuẩn hoá về `+84…` | Mới | Đăng nhập bằng số điện thoại (tab 7) | Giữ nguyên |
| Đo lường, log | Micrometer + CloudWatch registry; log JSON có sẵn của Spring Boot, `requestId` trong MDC; che số điện thoại | ĐT | Chỉ đẩy vài số đo cần cảnh báo để giữ chi phí thấp | Thêm OpenTelemetry khi có nhiều dịch vụ |

### 2.2 Cơ sở dữ liệu

| Hạng mục | Công nghệ | Nguồn | Ghi chú |
|---|---|---|---|
| Hệ quản trị | PostgreSQL 18 + PostGIS 3.6, mỗi phân hệ một schema | ĐT | Chạy trong container ở mức A; mức B chuyển sang RDS mà không sửa mã |
| Tìm kiếm | `pg_trgm` + chỉ mục GIN trên `code`, `customer_ref`, tên khách hàng | ĐT | Không cần Elasticsearch ở quy mô này |
| Vị trí | Bảng phân vùng theo tháng, chỉ mục BRIN; tạo và xoá phân vùng qua hàm `SECURITY DEFINER` | ĐT + Đ-09 | |
| Bất biến | Trigger chặn sửa xoá, chỉ cấp `SELECT, INSERT` cho `driver_events`, `audit_log`, `statement_versions` | ĐT | |
| Nhiều công ty | Cột `company_id` ở mọi bảng; về sau thêm Row-Level Security | ĐT | Casbin dùng chính `company_id` làm miền, nên hai lớp khớp nhau |
| Sao lưu | pgBackRest (WAL lên S3 tối đa 15 phút) + snapshot EBS | ĐT | |

### 2.3 Giao diện web điều phối (`apps/admin`)

| Hạng mục | Công nghệ | Nguồn | Vì sao |
|---|---|---|---|
| Nền | React 19, TypeScript strict, Vite 8 | ĐT | |
| Kiểu ứng dụng và cách phục vụ | **SPA build thành file tĩnh** (`vite build` → `dist/`), không render phía máy chủ (không Next.js, không Remix). Caddy phục vụ `/` (web điều phối) và `/driver/` (PWA, `base: '/driver/'`), có `try_files` về `index.html`. Caddy chuyển `/api/*` và `/p/*` (đường dẫn ảnh trong bảng kê, Đ-25) sang ứng dụng Java. `index.html` và `sw.js` đặt `Cache-Control: no-cache`; file có mã băm trong tên cache 1 năm | ĐT + Đ-21 | Không cần Node.js chạy trên máy chủ; deploy giao diện chỉ là chép file, không khởi động lại ứng dụng Java. Về sau có thể chuyển lên S3 + CloudFront mà không sửa mã |
| Thành phần | antd 6, `ConfigProvider` locale `vi_VN`, theme chung trong `packages/ui` | ĐT | Bảng dữ liệu mạnh, có sẵn tiếng Việt |
| Định tuyến | TanStack Router | Mới | Tham số tìm kiếm có kiểu, nên bộ lọc danh sách đơn và chuyến nằm trên URL và chia sẻ được; tích hợp tốt với TanStack Query |
| Dữ liệu máy chủ | TanStack Query; `invalidateQueries` khi có tin SSE | ĐT | |
| Gọi API | `openapi-typescript` + `openapi-fetch` (`packages/api-client`) | ĐT | Kiểu sinh từ `openapi.yaml` |
| Biểu mẫu | React Hook Form + Zod (`useFieldArray` cho điểm của đơn và dòng hàng) | ĐT | |
| Ngày giờ | dayjs (antd dùng sẵn) + plugin `utc`, `timezone`, cố định `Asia/Ho_Chi_Minh` | Mới | Không thêm thư viện ngày giờ thứ hai |
| Số | `Intl.NumberFormat('vi-VN')` trong `packages/domain` | Mới | `8.450,5 kg` |
| Bản đồ | MapLibre GL JS + giao thức `pmtiles://`, gói trong một hook riêng (không dùng wrapper bên thứ ba) | ĐT | Ít phụ thuộc, toàn quyền cập nhật nguồn GeoJSON |
| Biểu đồ (RPT-03) | Apache ECharts | Mới | Ổn định, ít phụ thuộc, hỗ trợ tiếng Việt |
| Cập nhật trực tiếp | `EventSource` (SSE) | ĐT | |
| Ẩn hiện nút theo quyền | Thành phần `<Can perm="…">` đọc danh sách quyền từ `GET /me` (do Casbin tính) | Mới | Chỉ để giao diện gọn; máy chủ mới là nơi quyết định |

### 2.4 Ứng dụng tài xế (`apps/driver`, PWA)

| Hạng mục | Công nghệ | Nguồn | Ghi chú |
|---|---|---|---|
| Vỏ ứng dụng | React 19 + Vite 8 + vite-plugin-pwa, chiến lược **`injectManifest`** | ĐT + Mới | Cần service worker tự viết để xử lý `push` và `notificationclick`; `generateSW` không làm được |
| Lưu trên máy | Dexie (IndexedDB) + `useLiveQuery` của `dexie-react-hooks` | ĐT | Bảng `trips`, `stops`, `tasks`, `outbox`, `blobs`, `meta` |
| Đồng bộ | Mã TypeScript tự viết; khoá bằng Web Locks API; chạy khi có sự kiện `online`, `visibilitychange` và mỗi 20 giây | ĐT | Không dựa vào Background Sync |
| ID sự kiện | Gói `uuid` (hàm `v7`) | Mới | |
| Băm ảnh | Web Crypto `crypto.subtle.digest('SHA-256')` | ĐT | |
| Camera | `getUserMedia` + canvas (cạnh dài 1.600 px, JPEG chất lượng 0,75, in giờ, toạ độ, mã chuyến lên ảnh) | ĐT | Dự phòng bằng `<input capture>` khi trình duyệt không cho dùng camera |
| Chữ ký | `signature_pad` | ĐT | |
| Vị trí | Geolocation API (`getCurrentPosition` mỗi thao tác; `watchPosition` lấy tối đa 1 điểm mỗi phút trong ca) | ĐT | Chỉ chạy khi trong ca và tài xế đã đồng ý (BR-28) |
| Biểu mẫu | React Hook Form + Zod | ĐT | |
| Thành phần | Dùng chung theme `packages/ui`, nhưng **không dùng antd** cho màn hình tài xế; tự làm thành phần lớn (chữ ≥ 17 px, vùng bấm ≥ 48 px) | Mới | Gói nhẹ, tải nhanh trên máy Android tầm thấp, dễ đạt tiêu chí "nhìn rõ ngoài nắng" |

### 2.5 Kiểm thử và chất lượng

| Tầng | Công nghệ | Nguồn |
|---|---|---|
| Chạy kiểm thử | `./mvnw verify`: Surefire chạy kiểm thử đơn vị, Failsafe chạy kiểm thử tích hợp (`*IT`), JaCoCo chặn build nếu `domain/` dưới 90% | Mới (ADR-19) |
| Quy tắc nghiệp vụ | JUnit 5, AssertJ; jqwik cho máy trạng thái và đồng bộ | ĐT |
| Tích hợp | Testcontainers (`postgis/postgis:18-3.6`, **Redis**, RustFS thay S3), WireMock | ĐT + ADR-20 + Đ-30 |
| Phân hệ | Scenario API của Spring Modulith | ĐT |
| Quyền | REST Assured, bảng tham số sinh từ ma trận quyền Đ-11; **kiểm thử chính sách Casbin** chạy độc lập không cần HTTP | ĐT + Mới |
| Kiến trúc | ArchUnit | Mới |
| Giao diện | Vitest + Testing Library; `fake-indexeddb` cho Dexie | ĐT + Mới |
| Đầu cuối | Playwright (`context.setOffline(true)` cho các luồng mất mạng) | ĐT |
| Tải | k6 | ĐT |
| Bảo mật | gitleaks, Semgrep, Trivy, Dependabot | ĐT |
| Hợp đồng API | oasdiff | ĐT |

### 2.6 Hạ tầng

Giữ nguyên tab 8 của đặc tả: EC2 t4g.medium (ARM), Docker Compose (Caddy, ứng dụng, PostgreSQL + pgBackRest), ba bucket S3, SSM Parameter Store, CloudWatch, Route 53, Terraform, GitHub Actions (OIDC) → ECR.

**Thêm container `redis`** (ADR-20):
- Chỉ ở mạng nội bộ Docker, không mở cổng; mật khẩu lấy từ SSM.
- `maxmemory 128mb`, `allkeys-lru`, không lưu xuống đĩa.
- Bộ nhớ dự phòng của máy còn khoảng 0,65 GB.
- Mức C chuyển sang Amazon ElastiCache (engine Valkey hoặc Redis OSS).

Thay đổi trong CI/CD theo ADR-19:
- **Pull request, phần máy chủ:**
  - `actions/setup-java` (Corretto 25, cache Maven).
  - `./mvnw -B verify`, gồm: biên dịch, kiểm thử đơn vị, kiểm thử tích hợp có PostGIS thật, Modulith verify, ArchUnit, `spotless:check`, JaCoCo, sinh `openapi.yaml`.
  - Sau đó `git diff --exit-code api/openapi.yaml` và oasdiff.
- **Pull request, phần giao diện:** `pnpm verify` (lint, typecheck, test, build cho mọi package; Đ-30).
- **Merge vào `master` (Đ-30):**
  - `./mvnw -B -DskipTests package` tạo JAR, rồi `docker buildx` (ARM64, base `amazoncorretto:25-al2023-headless`) chép JAR vào ảnh.
  - Hai thư mục `dist/` của giao diện được đóng gói rồi chép vào `/opt/tms/web` như tab 8.

### 2.7 Redis: cache và kênh tin giữa các máy chủ (ADR-20)

**Redis làm gì và không làm gì**

| Redis làm | Redis không làm (vẫn ở PostgreSQL) |
|---|---|
| Cache dùng chung cho mọi máy chủ (Spring Cache + `RedisCacheManager`, client Lettuce) | Phiên đăng nhập (Spring Session JDBC) |
| Kênh pub/sub `tms:{env}:authz:policy-changed` cho watcher Casbin | Khoá việc nền (ShedLock) |
| Kênh pub/sub `tms:{env}:sse` để phát tin SSE tới máy chủ đang giữ kết nối | Outbox sự kiện (Modulith), khoá chống gửi trùng, bộ đếm giới hạn gọi, chính sách quyền |

Lý do cột phải vẫn ở PostgreSQL: đó là dữ liệu mà mất đi thì hệ thống sai. Ví dụ tài xế đang mất sóng bị đăng xuất, việc nền chạy trùng, sự kiện bị mất, giới hạn đăng nhập bị mở. Redis chạy không lưu xuống đĩa, nên **xoá sạch Redis bất cứ lúc nào cũng không làm sai dữ liệu**.

**Các cache**

Khoá cache có dạng `tms:{env}:cache:{tên}::{companyId}:{khoá}`; danh mục toàn hệ thống (`license-class-rules`) dùng `global` thay cho `companyId`. Giá trị lưu dạng JSON (Jackson). Cache dùng `transactionAware()` nên chỉ bị xoá sau khi giao dịch commit.

| Tên cache | Nội dung | TTL | Xoá khi |
|---|---|---|---|
| `settings` | Tham số cài đặt (Đ-12) | 10 phút | Sửa tham số |
| `reason-codes` | Danh mục lý do theo nhóm | 1 giờ | Sửa danh mục |
| `license-class-rules` | Quy tắc hạng GPLX (Đ-14) | 1 ngày | Chạy migration `R__` (xoá khi ứng dụng khởi động) |
| `vehicle-types` | Loại xe | 1 giờ | Sửa loại xe |
| `compliance-doc-types` | Loại giấy tờ | 1 giờ | Sửa loại giấy tờ |
| `customer-proof-rules` | Yêu cầu bằng chứng và chứng từ theo khách. `dispatch` đọc khi gửi chuyến để chép vào việc tại điểm (Đ-24); `order` đọc khi tạo đơn. Không chứa dữ liệu cá nhân | 1 giờ | Sửa khách hàng |
| `geocode` | Kết quả tìm địa chỉ | Theo điều khoản của nhà cung cấp (chốt cùng ADR-15) | Hết hạn |

**Quy tắc**
- **Không** cache dữ liệu cá nhân: họ tên, số điện thoại, vị trí tài xế.
- **Không** cache dữ liệu thay đổi liên tục: bảng điều phối, vị trí xe, danh sách đơn. Những dữ liệu này đọc thẳng bằng SQL, sau khi đã có chỉ mục.
- Redis lỗi: `CacheErrorHandler` ghi log, tăng số đo `tms.cache.errors` rồi đọc thẳng PostgreSQL. Health indicator của Redis không làm ứng dụng chuyển sang DOWN. CloudWatch cảnh báo khi Redis lỗi quá 5 phút.
- Cấu hình mức A:
  - container trong Compose, mạng nội bộ, `requirepass` từ SSM;
  - `maxmemory 128mb`, `allkeys-lru`;
  - `save ""`, `appendonly no`.

  Mức C: ElastiCache, một node chính và một bản sao.

---

## 3. Phân quyền bằng jCasbin

### 3.1 Phân vai giữa Spring Security và Casbin

| Câu hỏi | Ai trả lời | Cơ chế |
|---|---|---|
| Người này là ai, phiên còn hiệu lực không? | Spring Security | Spring Session JDBC, cookie, CSRF |
| Người này có được làm hành động X trong công ty Y không? | **Casbin** | `enforcer.enforce(userId, companyId, "trip.dispatch")` |
| Người này được thấy những dòng dữ liệu nào? | SQL của từng truy vấn | `AccessScope`: tài xế chỉ thấy chuyến của mình (BR-19); điều phối chỉ thấy chi nhánh được gán |
| Quy tắc nghiệp vụ về người làm (không tự duyệt, BR-25, Đ-15) | Domain | Kiểm trong aggregate, có kiểm thử mang mã BR |

Casbin trả lời câu **"được hay không"**. Câu **"thấy những dòng nào"** để SQL trả lời. Lý do: Casbin không lọc được một danh sách hiệu quả, và BR-19 yêu cầu trả **404** (không tiết lộ chuyến có tồn tại) chứ không phải 403.

### 3.2 Mô hình

```ini
# backend/src/main/resources/authz/model.conf
[request_definition]
r = sub, dom, perm

[policy_definition]
p = sub, dom, perm

[role_definition]
g = _, _, _

[policy_effect]
e = some(where (p.eft == allow))

[matchers]
m = g(r.sub, p.sub, r.dom) && r.dom == p.dom && r.perm == p.perm
```

- `sub`: mã người dùng (UUID); `p.sub`: mã vai trò (`DISPATCHER`…).
- `dom`: `company_id`. Sẵn sàng cho nhiều công ty (PTN-01): một người có thể có vai trò khác nhau ở công ty khác nhau mà không đổi mô hình.
- `perm`: mã quyền ở tab 7 (`trip.dispatch`, `period.reopen.approve`…), giữ nguyên danh mục đã chốt ở Đ-11.

Mình cố ý **không** viết chính sách theo đường dẫn HTTP (kiểu `keyMatch2("/api/v1/trips/:id", …)`). Lý do:
- Chính sách theo đường dẫn chỉ bảo vệ lời gọi HTTP, không bảo vệ use case được gọi từ việc nền hay nơi nhận sự kiện. Đặc tả yêu cầu kiểm ở tầng use case.
- Đổi đường dẫn là vỡ chính sách mà không ai biết.

Để vẫn thấy rõ **"API nào cần quyền gì"**, springdoc thêm trường `x-permission` vào mỗi API trong `openapi.yaml`, lấy từ annotation của use case.

### 3.3 Nơi lưu chính sách: adapter trên `JdbcClient` + watcher Redis (ADR-21, ADR-25)

```
 Use case identity (1 giao dịch)                   Máy chủ A                Máy chủ B, C…
 ─────────────────────────────────                 ─────────               ─────────────
 kiểm vai trò, mã quyền có tồn tại
 CasbinRuleStore ghi casbin_rule        ─┐
 tăng identity.authz_policy_version     ├─ COMMIT ─► loadPolicy()
 ghi audit_log                          ┘           PUBLISH tms:{env}:authz:policy-changed ─► loadPolicy()
                                                      (Redis pub/sub)
 bù khi mất tin: mỗi 60 giây so authz_policy_version ──────────────────────────────► loadPolicy() nếu lệch
```

- **Bảng `identity.casbin_rule`** (cấu trúc chuẩn Casbin, Flyway tạo) là **nguồn dữ liệu duy nhất** cho gán quyền:
  - `p, <role_code>, <company_id>, <permission_code>` (vai trò có quyền gì);
  - `g, <user_id>, <role_code>, <company_id>` (người giữ vai trò nào).
  
  `identity.roles` chỉ còn giữ thông tin mô tả vai trò (tên, `is_system`); `identity.permissions` giữ danh mục mã quyền. Bỏ `role_permissions` và `user_roles` (Đ-23).
- **Adapter tự viết (ADR-25):** `CasbinRuleStore` đọc, ghi bằng `JdbcClient`, nên ghi chính sách nằm trong **cùng giao dịch** với use case và nhật ký thao tác; `CasbinPolicyAdapter` chỉ đưa bản đã đọc vào enforcer. Không dùng `jdbc-adapter` của jCasbin vì nó tự `commit()`. Bảng do Flyway tạo, vì `tms_app` không có quyền DDL.
- **Chỉ ghi qua use case của `identity`**, quyền `user.manage`:
  - Use case kiểm vai trò và mã quyền có tồn tại (vì `casbin_rule` không có khoá ngoại).
  - Ghi qua `CasbinRuleStore`, ghi nhật ký, tăng phiên bản chính sách.
  - Không sửa enforcer trong bộ nhớ trước khi commit. Nhờ vậy bộ nhớ chỉ chứa dữ liệu đã commit, và rollback không để lại dấu vết.
- **Sau commit:** máy hiện tại gọi `loadPolicy()`. `RedisPolicyWatcher` (cài interface `Watcher` của jCasbin, dùng Spring Data Redis) phát tin. Các máy khác nhận tin có phiên bản mới hơn thì `loadPolicy()`.
- **Bảo đảm đúng khi có nhiều máy chủ:**
  1. Bình thường: mọi máy nạp lại gần như tức thì nhờ Redis.
  2. Redis mất tin hoặc đang hỏng: việc nền mỗi 60 giây so `identity.authz_policy_version` và nạp lại nếu lệch. Độ trễ tối đa là 60 giây.
  3. Khi kết nối Redis được lập lại thì nạp lại ngay.
  4. Khoá tài khoản và thu hồi phiên **không** đi qua Casbin: xoá phiên trong Spring Session JDBC có hiệu lực ngay trên mọi máy.
- Dùng `SyncedEnforcer`: an toàn khi nhiều luồng và virtual threads cùng kiểm quyền; `loadPolicy()` giữ khoá ghi nên không ai thấy chính sách đang nạp dở. Toàn bộ chính sách chỉ vài trăm dòng và nằm trong bộ nhớ, nên kiểm quyền không phải truy vấn DB hay Redis.
- Không dùng `casbin-spring-boot-starter`, vì cần chắc chắn tương thích với Spring Boot 4. Cấu hình bằng một lớp `@Configuration`.
- **Kết quả kiểm ở Đợt 0 (P02-T01, 2026-12-01):**
  - `jdbc-adapter` 2.13.0 đặt được schema `identity` và tắt được tự tạo bảng, nhưng giữ riêng một kết nối và tự `commit()`, nên không ghi được cùng giao dịch → adapter tự viết (ADR-25).
  - Watcher dựng sẵn dùng Lettuce (`jcasbin-lettuce-redis-watcher` 1.1.0) tạo client Redis riêng, tin không mang phiên bản, không nạp lại khi nối lại → viết `RedisPolicyWatcher`.

### 3.4 Điểm kiểm tra trong mã

```java
// shared/security — phân hệ nào cũng dùng được, không phụ thuộc identity
@Target(METHOD) @Retention(RUNTIME)
public @interface RequiresPermission {
  Permission[] value() default {};   // cần đủ mọi quyền liệt kê (thường chỉ một)
  Permission[] anyOf() default {};   // cần ít nhất một, vd. /stream: MAP_VIEW hoặc TRIP_READ
}
// ba đánh dấu còn lại: @AuthenticatedOnly, @PublicEndpoint, @SystemOnly (Đ-25)

public interface PermissionChecker {           // identity cung cấp bản cài bằng Casbin
  boolean isAllowed(Actor actor, Permission permission);
}

// dispatch/application — một use case, một giao dịch
@Service
class AssignTripUseCase {
  @RequiresPermission(Permission.TRIP_DISPATCH)
  @Transactional
  public AssignResult handle(AssignTripCommand cmd) { … }
}
```

- `Permission` là enum trong `shared`, giữ mã quyền dạng chuỗi. Một kiểm thử đảm bảo enum khớp đúng bảng `identity.permissions`.
- Một `AuthorizationManager<MethodInvocation>` được đăng ký vào method security của Spring Security.
  - Nó đọc `@RequiresPermission`, lấy `Actor` (userId, companyId, vai trò) từ `SecurityContext`, rồi gọi `PermissionChecker`.
  - Bị từ chối thì ném `AccessDeniedException` → 403 `FORBIDDEN`.
- `PermissionChecker` nằm trong `shared`; `identity` cài bằng Casbin. Nhờ đảo phụ thuộc, các phân hệ khác không gọi trực tiếp `identity`, đúng bảng phụ thuộc ở tab 1.
- **Bốn loại đánh dấu** (Đ-25). Mọi use case có đúng một loại; **ArchUnit** chặn build nếu thiếu hoặc thừa.

  | Đánh dấu | Ai được gọi |
  |---|---|
  | `@RequiresPermission` | Người dùng có quyền, Casbin quyết định |
  | `@AuthenticatedOnly` | Mọi người đã đăng nhập (`/me`, đổi mật khẩu, thông báo của mình, đọc tham số) |
  | `@PublicEndpoint` | Không cần đăng nhập, bắt buộc có giới hạn gọi (`/auth/login`, `/p/{code}`) |
  | `@SystemOnly` | Chỉ `Actor.system()` (việc nền, nơi nhận sự kiện) |

- **`SYSTEM` không phải vai trò trong Casbin.** Việc nền chỉ gọi use case `@SystemOnly`; `Actor.system()` gọi use case `@RequiresPermission` thì bị từ chối. Nhật ký ghi `actor_roles = {SYSTEM}`. Nhờ vậy không phải duy trì một tập quyền riêng cho việc nền.
- `GET /me` trả `enforcer.getImplicitPermissionsForUser(userId, companyId)` để giao diện ẩn hiện nút.

### 3.5 Kiểm thử phân quyền

1. **Kiểm thử chính sách** (không cần HTTP, chạy rất nhanh): nạp dữ liệu khởi tạo Đ-11 vào `Enforcer`, rồi kiểm toàn bộ ma trận 5 vai trò × 32 mã quyền theo một file kỳ vọng `permission-matrix.yaml`.
2. **Kiểm thử endpoint** (REST Assured, theo tab 9): mỗi endpoint × mỗi vai trò, mong đợi 2xx, 403 hoặc 404. Danh sách endpoint `/api/v1/**` và `x-permission` lấy từ `/v3/api-docs` của ứng dụng đang chạy (cùng nội dung `openapi.yaml`, Đ-32), nên endpoint mới không bị quên.
3. **Nhiều máy chủ** (Testcontainers PostGIS + Redis, hai `SyncedEnforcer` mô phỏng hai máy):
   - đổi quyền ở A → B thấy trong 1 giây;
   - dừng Redis rồi đổi quyền → B bắt kịp trong 60 giây nhờ so phiên bản;
   - use case rollback → không máy nào thấy thay đổi;
   - Redis khởi động lại → B nạp lại ngay.

---

## 4. Từng chức năng dùng công nghệ gì

Quy ước chung cho mọi chức năng, không nhắc lại trong bảng:
- Use case có một trong bốn đánh dấu quyền (thường là `@RequiresPermission`, Casbin quyết định) và `@Transactional`.
- Có ghi nhật ký thao tác (mục 5).
- Biểu mẫu dùng React Hook Form + Zod; dữ liệu máy chủ đi qua TanStack Query và `packages/api-client`.
- Danh sách web dùng antd `Table`, bộ lọc nằm trong tham số URL của TanStack Router.

### 4.1 Nền tảng & tài khoản

| Mã | Chức năng | Máy chủ | Giao diện | Kiểm thử trọng tâm |
|---|---|---|---|---|
| PLT-01 | Đăng nhập & tài khoản | `identity`: Spring Security, endpoint đăng nhập JSON, `Argon2PasswordEncoder`, libphonenumber; Spring Session JDBC (web 8 giờ, tài xế 30 ngày); Bucket4j (PostgreSQL) đếm lần sai theo cặp tài khoản và địa chỉ, theo tài khoản (khoá bằng cột `locked_until`) và 20 lần/phút/IP (Đ-72); `user_sessions` + xoá phiên Spring Session để thu hồi từ xa | Trang đăng nhập (web và PWA); PWA sinh `deviceId` bằng UUIDv7 và lưu trong IndexedDB; buộc đổi mật khẩu lần đầu | Khoá sau 5 lần sai; thu hồi phiên → 401 `SESSION_REVOKED`; thiếu CSRF → 403 |
| PLT-02 | Phân quyền theo vai trò | `identity`: **jCasbin** (RBAC có miền, `SyncedEnforcer`); **adapter trên `JdbcClient`** cho `identity.casbin_rule` trong cùng giao dịch (ADR-25); **watcher Redis** + so `authz_policy_version` mỗi 60 giây; `@RequiresPermission`; `AccessScope` cho giới hạn chi nhánh | Màn hình vai trò: bảng quyền dạng ô đánh dấu; `<Can>` ẩn hiện nút | Ma trận chính sách; mọi endpoint × vai trò; ArchUnit; hai máy chủ cùng Redis (mục 3.5) |
| PLT-03 | Thông báo | `notification`: `@ApplicationModuleListener` cho `TripDispatched`, `TripRejected`, `SosRaised`…; `PushSender` (thư viện chọn theo ADR-16, khoá VAPID từ SSM); xoá đăng ký khi nhận 404/410; bảng `notifications`; tin `work-item` qua SSE | Service worker xử lý `push` và `notificationclick` (mở đúng chuyến); antd `Badge` + danh sách thông báo; trên iPhone chỉ xin quyền sau khi tài xế bấm nút | `PushSender` giả lập ghi vào bộ nhớ; idempotent khi sự kiện phát lại; BR-29 |
| PLT-04 | Nhật ký thao tác | `audit`: bản ghi `AuditRecord` (kiểu trong `shared`) được phát **đồng bộ** và ghi trong cùng giao dịch (mục 5); trigger chặn sửa, xoá; quyền DB chỉ `SELECT, INSERT`; ghi `PERSONAL_DATA_VIEWED` / `EXPORTED` | Bảng lọc theo đối tượng, người, thời gian; xem giá trị trước và sau | Ghi nhật ký lỗi thì thay đổi bị huỷ theo; `UPDATE audit_log` bị DB từ chối (BR-30) |
| PLT-05 | Cài đặt & danh mục lý do | `settings`: danh sách khoá khai báo trong mã (kiểu, giới hạn, mặc định), giá trị JSONB; cache Redis `settings` và `reason-codes`, `@CacheEvict` sau commit; `R__` chỉ thêm khi chưa có (Đ-13) | Biểu mẫu sinh từ thông tin của khoá; bảng lý do theo nhóm, sắp thứ tự | Giá trị ngoài giới hạn bị từ chối; cache được làm mới |
| PLT-06 | Đồng ý xử lý dữ liệu vị trí | `identity`: bảng `consents` (theo phiên bản chính sách); phát `ConsentGranted`, `ConsentWithdrawn`. `execution` và `tracking` mỗi bên giữ bảng tra cứu đồng ý riêng để bỏ toạ độ và ngừng nhận vị trí điện thoại (Đ-24) | PWA: màn hình chính sách hiện **trước** khi trình duyệt xin quyền vị trí; nút rút đồng ý | BR-28: máy chủ bỏ toạ độ khi không có đồng ý hoặc ngoài ca |

### 4.2 Danh mục dữ liệu

| Mã | Chức năng | Máy chủ | Giao diện | Kiểm thử trọng tâm |
|---|---|---|---|---|
| MDM-01 | Loại xe | `masterdata`: entity JPA `VehicleType` (tải trọng, khối lượng toàn bộ, thể tích, pallet, kiểu thùng, thiết bị) | Biểu mẫu antd; nhập số theo kiểu Việt Nam | Kiểm tra kiểu thùng và giá trị âm |
| MDM-02 | Hồ sơ xe & giấy tờ | `fleet`: `vehicles`, `compliance_documents`, `compliance_document_types`; chuẩn hoá biển số; ảnh giấy tờ đưa lên S3 bằng URL ký sẵn (`FileStorage`) | antd `Upload` PUT thẳng lên S3; nhãn hạn giấy tờ theo màu | Trùng biển số → 409 `DUPLICATE`; kiểm tra định dạng ảnh |
| MDM-03 | Hồ sơ tài xế | `fleet`: `drivers` (họ tên, số điện thoại đọc qua `IdentityApi`, Đ-14), GPLX là `compliance_documents`, `driver_leaves`; bảng `license_class_rules` | Hiện "hạng cần có" được tính sẵn cho từng xe | Quy tắc hạng GPLX cho bằng mới và bằng cũ (BR-08) |
| MDM-04 | Khách hàng & bên giao nhận | `masterdata`: `customers` (yêu cầu bằng chứng, chứng từ gốc, cờ không ghép chung), `parties`; tìm kiếm bằng `pg_trgm`. Yêu cầu bằng chứng được `dispatch` chép vào từng việc tại điểm khi gửi chuyến; yêu cầu trả chứng từ được `order` chép vào đơn (Đ-24) | Biểu mẫu có phần "Yêu cầu bằng chứng" | Giá trị mặc định của yêu cầu bằng chứng |
| MDM-05 | Hợp đồng | `masterdata`: `contracts`; `PeriodCalculator` thuần Java trong `domain/` (`java.time`, `Asia/Ho_Chi_Minh`) cho kỳ tuần, nửa tháng, tháng có ngày cắt; file hợp đồng lên S3 | Xem trước 3 kỳ kế tiếp trên biểu mẫu | **jqwik**: các kỳ liên tiếp không hở, không chồng; ngày cắt 26 → 25 |
| MDM-06 | Địa điểm thường dùng | `masterdata`: `locations` (`geography(Point)`, Hibernate Spatial, chỉ mục GiST); `GeocodingProvider` (Google, Vietmap hoặc Goong theo ADR-15) + Resilience4j; kết quả cache Redis `geocode` với TTL theo điều khoản của nhà cung cấp; `GET /geocode` để khoá API nằm ở máy chủ | MapLibre: kéo ghim cổng nhận hàng, vẽ vòng bán kính; ô tìm chờ 400 ms và tối thiểu 3 ký tự | WireMock: phản hồi lỗi 5xx, hết giờ, bị giới hạn gọi |
| MDM-07 | Nhà xe thuê ngoài | `masterdata`: `carriers`, `carrier_vehicles`, `carrier_drivers` | Bảng con trong trang nhà xe | – |

### 4.3 Đơn hàng

| Mã | Chức năng | Máy chủ | Giao diện | Kiểm thử trọng tâm |
|---|---|---|---|---|
| ORD-01 | Tạo đơn vận chuyển | `order`: aggregate `Order` + `OrderPoint` + `OrderItem`; BR-01, BR-02 trong `domain/`; bộ lọc `Idempotency-Key` + bảng `shared.idempotency_keys`; mã `DH-yymm-nnnnn` từ `code_counters`; phát `OrderCreated` | `useFieldArray` cho các điểm và dòng hàng; chọn địa điểm từ danh mục hoặc ghim trên MapLibre; Zod khớp giới hạn của máy chủ | BR01, BR02; gửi trùng `Idempotency-Key` trả lại kết quả cũ |
| ORD-02 | Tách đơn | `order`: use case tách đơn, cộng dồn bằng `BigDecimal` (BR-03), phát `OrderSplit` | Hộp thoại chia số lượng, hiện phần còn lại | BR03 vượt đơn cha bị chặn; đơn cha không gán được vào chuyến |
| ORD-03 | Sửa / huỷ / hẹn lại | `order`: `OrderStatusCalculator` là hàm thuần (bảng ở tab 2), đầu vào là `order_points.status` cập nhật từ sự kiện `StopTaskChanged` (Đ-29); BR-04, BR-05; cờ khoá kỳ trên đơn, cập nhật từ `PeriodClosed` / `PeriodReopened` (BR-24) | Chọn lý do từ danh mục; báo "huỷ muộn" | jqwik cho cách tính trạng thái đơn; BR04, BR05, BR24 |
| ORD-04 | Giao thất bại & hoàn hàng | `dispatch` điều phối `POST /work-items/{id}/resolve-return` với ba cách xử lý: gọi `OrderApi` tạo đơn trả, tự thêm việc lấy đã `DONE` (`origin_event_id`) và điểm giao vào chuyến trong một giao dịch; tham số `dispatch.return_auto_attach` (Đ-17) | Ba nút trên việc cần xử lý; biểu mẫu đơn trả điền sẵn | BR06 (các ca ở Đ-17) |
| ORD-05 | Tìm kiếm, lọc & xuất Excel | `order`: SQL động bằng `JdbcClient` (bộ dựng điều kiện có tham số), `pg_trgm`; xuất qua `export_jobs` → POI `SXSSFWorkbook` → S3 → URL ký sẵn có hạn 1 giờ | Bộ lọc trên URL; nút xuất hiện tiến độ rồi tải file | `EXPLAIN ANALYZE` trên dữ liệu giả lập 1 năm; xuất 50.000 dòng trong giới hạn bộ nhớ |

### 4.4 Điều phối

| Mã | Chức năng | Máy chủ | Giao diện | Kiểm thử trọng tâm |
|---|---|---|---|---|
| DSP-01 | Lập chuyến | `dispatch`: aggregate `Trip` với máy trạng thái (chuyển trạng thái là sealed interface, sai thì 409); `stops`, `stop_tasks` (chỉ mục duy nhất có điều kiện; khi gửi chuyến thì chép yêu cầu bằng chứng của khách vào từng việc, Đ-24); `trip_assignments` ghi lịch sử; mã `CX-…`; giấy vận tải `GET /trips/{id}/waybill.pdf` dựng từ Thymeleaf (Đ-18) | Hai cột: đơn chờ ↔ chuyến đang lập; nút lên/xuống để sắp điểm (kéo thả là DSP-07, giai đoạn 2) | jqwik cho máy trạng thái chuyến; một việc tại điểm chỉ có một bản còn hiệu lực |
| DSP-02 | Gán xe & tài xế có kiểm tra | `dispatch` `domain/EligibilityPolicy`: BR-07 (tải lớn nhất cộng dồn theo thứ tự điểm, `BigDecimal`), BR-08 (bảng quy tắc GPLX), BR-09 (cảnh báo: trùng lịch, khách không ghép chung, pallet, tài xế nghỉ); kết quả là sealed interface; dữ liệu lấy qua `FleetApi`, `MasterdataApi` | Danh sách đủ điều kiện kèm lý do loại; hộp xác nhận cảnh báo → `acknowledgedWarnings` | BR07, BR08, BR09 (cả hai ca đúng và vi phạm); luồng Playwright số 2 |
| DSP-03 | Màn hình điều phối & việc cần xử lý | `dispatch`: `/dispatch-board` đọc chuyến bằng một truy vấn SQL trong `dispatch`, ghép đơn chờ và xe qua `OrderApi`, `FleetApi` (Đ-38); `work_items`; SSE bằng `SseEmitter` trên virtual threads, nhịp giữ kết nối 25 giây; việc nền BR-29 (ShedLock) | `EventSource` → `invalidateQueries`; lịch xe theo ngày; âm thanh khi có SOS | Tin SSE bị mất không làm sai dữ liệu; BR29 |
| DSP-04 | Đổi xe / tài xế | `dispatch`: use case chuyển chuyến (BR-26, Đ-04: `TRANSFERRED` → `COMPLETED`), `TripTransferred` | Chọn các điểm chưa làm để chuyển sang chuyến mới | BR26; luồng Playwright số 7 |
| DSP-05 | Chuyến xe thuê ngoài | `dispatch`: `kind = OUTSOURCED` bỏ qua `DISPATCHED`/`ACCEPTED`; mốc giờ nhập qua luồng nhập bù | Biểu mẫu chọn nhà xe, gợi ý biển số và tài xế thường dùng | Máy trạng thái của chuyến thuê ngoài; luồng Playwright số 8 |
| DSP-06 | Nhập bù thay tài xế | `execution` (endpoint thuộc `execution`, Đ-24): `POST /trips/{id}/backfill-events`, quyền `trip.backfill`, dùng **cùng** bộ xử lý sự kiện tài xế với `source = BACKFILL` | Dòng thời gian của chuyến; bắt buộc lý do và ảnh | BR18; cờ `backfilled` hiện trên bảng kê |

### 4.5 Ứng dụng tài xế

| Mã | Chức năng | Máy chủ | Ứng dụng tài xế (PWA) | Kiểm thử trọng tâm |
|---|---|---|---|---|
| DRV-01 | Ca làm việc & cài đặt | `execution`: aggregate `Shift`, việc nền tự đóng ca (BR-27); `/driver/bootstrap` | `manifest.webmanifest`, màn hình hướng dẫn cài cho Android và iPhone (nhận biết chế độ `standalone`), `navigator.storage.persist()`, `watchPosition` tối đa 1 điểm mỗi phút | BR27; trên iOS chưa cài vào màn hình chính thì không cho đăng nhập |
| DRV-02 | Danh sách & chi tiết chuyến | `execution` phục vụ `/driver/trips?since=`, đọc qua `DispatchApi`; con trỏ theo `(updated_at, id)`; chỉ trả chuyến có `driver_user_id` là người đang đăng nhập (BR-19 → 404, Đ-27) | Dexie lưu `trips`, `stops`, `tasks`; `useLiveQuery`; màn hình giấy vận tải xem được khi mất sóng (Đ-18); nhận hoặc từ chối chuyến (sự kiện) | BR19; BR29 từ chối phải có lý do |
| DRV-03 | Dẫn đường | – | Mở `https://www.google.com/maps/dir/?api=1&destination={lat},{lon}&travelmode=driving` | – |
| DRV-04 | Mốc giờ tại điểm | `execution` `DriverEventProcessor`: mỗi sự kiện một giao dịch (`TransactionTemplate`); `INSERT … ON CONFLICT (id) DO NOTHING` (BR-15); máy trạng thái điểm dừng; BR-10 tính khoảng cách Haversine bằng Java thuần trong `domain/`; BR-11 cờ `out_of_order`; BR-17 cờ `clock_skew` | Nút lớn đặt cuối màn hình; ghi sự kiện và cập nhật trạng thái trên máy trong **cùng một giao dịch Dexie** | **jqwik**: chuỗi sự kiện ngẫu nhiên, gửi lặp, đảo thứ tự → kết quả cuối giống nhau; BR10, BR11, BR15, BR17 |
| DRV-05 | Bằng chứng lấy & giao | `execution`: `POST /driver/uploads` cấp URL PUT ký sẵn (`S3Presigner`, checksum SHA-256, ≤ 2 MB, 15 phút); khi nhận sự kiện thì `HeadObject` kiểm checksum và kiểu file (magic bytes) rồi mới tạo `Proof`. Yêu cầu bằng chứng (BR-12) đọc từ việc tại điểm qua `DispatchApi`, không đọc từ `masterdata` (Đ-24) | `getUserMedia` → canvas → nén JPEG, in giờ, toạ độ, mã chuyến lên ảnh; `crypto.subtle` SHA-256; `signature_pad`; dự phòng `<input capture>` (cờ `capture_fallback`) | BR12 thiếu bằng chứng → `PROOF_REQUIRED`; chụp 20 ảnh liên tiếp không tràn bộ nhớ |
| DRV-06 | Ngoại lệ tại điểm | `execution`: `stop_issues` + `stop_issue_items`; phát `StopIssueReported` → `dispatch` tạo việc cần xử lý; xử lý hàng trả theo Đ-17 | Chọn loại ngoại lệ hợp lệ với loại điểm; nhập số lượng theo dòng hàng | BR13; loại ngoại lệ sai với loại điểm bị từ chối |
| DRV-07 | Số km đầu / cuối chuyến | `tracking` nhận `TripCompleted`, tính quãng đường (`VehiclePositionProvider.distanceKm`, không có thì `ST_Length` trên điểm đã lưu) cho cả chuyến và từng chặng, phát `TripDistanceMeasured`. `execution` nhận sự kiện đó, gắn cờ `odometer_anomaly` (BR-14), tính km có hàng / rỗng (Đ-24) | Ô nhập số kèm chụp đồng hồ; tuỳ chọn "Đồng hồ hỏng" | BR14 lệch quá 15% thì gắn cờ |
| DRV-08 | Báo sự cố / SOS | `execution` ghi `Incident` và phát `SosRaised`; `dispatch` tạo việc cần xử lý mức `CRITICAL`, việc nền leo thang (ShedLock) phát `SosEscalated`; `notification` đẩy thông báo (Đ-19, Đ-24) | Nút SOS giữ 2 giây; nút "Gọi trực ngay" (`tel:`); khi mất sóng báo "Chưa gửi được" | Đẩy tới người xử lý và danh sách trực; leo thang đúng một lần |
| DRV-09 | Hoạt động khi mất sóng | `execution`: `/driver/events:batch` (≤ 50 sự kiện, kết quả cho từng sự kiện); 426 vẫn xử lý cả lô (Đ-03); `client-logs` (Đ-10) | Workbox precache giao diện; hàng chờ `outbox` và `blobs` trong Dexie; bộ đồng bộ khoá bằng Web Locks; ảnh lên trước, sự kiện gửi sau; số thao tác chờ luôn hiện; bản cập nhật chỉ áp dụng khi hàng chờ trống | jqwik (máy chủ); Vitest + `fake-indexeddb` (bộ đồng bộ); luồng Playwright số 4 và 5 với `setOffline` |

### 4.6 Theo dõi, đội xe, chứng từ và đối soát

| Mã | Chức năng | Máy chủ | Giao diện | Kiểm thử trọng tâm |
|---|---|---|---|---|
| TRK-01 | Bản đồ đội xe trực tiếp | `tracking`: `vehicle_last_positions` (upsert), `/fleet-map` chỉ trả vị trí (một truy vấn SQL); tin `position` qua SSE theo mỗi lần hỏi API thiết bị | MapLibre + PMTiles trên S3; một nguồn GeoJSON được cập nhật tại chỗ bằng `setData`; trạng thái chuyến và điểm kế tiếp lấy từ `/dispatch-board`, ghép theo `vehicleId` (Đ-24); hiện nguồn và thời điểm của vị trí; ghi công "© OpenStreetMap contributors" | 30 xe cập nhật mỗi 30 giây mà giao diện không giật |
| TRK-02 | Kết nối thiết bị GSHT | `tracking`: adapter `VehiclePositionProvider` (`RestClient` + Resilience4j), việc nền mỗi 30 giây (ShedLock); ghi theo lô bằng `JdbcClient` với `ON CONFLICT DO NOTHING`; `device_mappings`; phân vùng qua hàm `SECURITY DEFINER`; `SimulatedPositionProvider` cho môi trường thử; xe mất vị trí thì phát `VehiclePositionStale` để `dispatch` tạo việc cần xử lý; nhận `PhoneLocationsRecorded` từ `execution` (Đ-24) | Màn hình gắn mã thiết bị với xe | WireMock với phản hồi thật đã ghi ở M2; cảnh báo vị trí cũ quá 10 phút |
| FLM-01 | Nhắc hạn & chặn giấy tờ hết hạn | `fleet`: việc nền 06:00 (ShedLock); `last_reminder_days` để không nhắc trùng; phát `DocumentExpiring`/`DocumentExpired`; `blocks_assignment` được dùng trong BR-07, BR-08 | `/fleet/expiring-documents` dạng bảng có màu theo mức | BR21; luồng Playwright số 10 |
| DOC-01 | Theo dõi chứng từ gốc | `documents`: aggregate `Paperwork` với máy trạng thái (BR-20); nhận `OrderCreated` (tạo bản ghi) và `StopTaskCompleted` (`paperworkCollected`); phát `PaperworkStatusChanged` | Danh sách đơn còn nợ chứng từ theo tài xế và theo khách; nút "Đã nhận" / "Đã trả khách" | BR20 không được bỏ bước |
| RPT-01 | Bảng kê đối soát theo khách | `settlement`: dòng bảng kê dựng từ sự kiện mang đủ dữ liệu (Đ-07, Đ-08); `PeriodAssigner` (BR-23, quy tắc theo hợp đồng); mỗi mẫu bảng kê là một lớp `StatementTemplate`; POI + PDF; đường dẫn ảnh `/p/{code}` (mã ngẫu nhiên 128 bit; `@PublicEndpoint` có giới hạn gọi; Caddy chuyển `/p/*` vào ứng dụng; trả 302 tới URL S3 ký sẵn 5 phút, Đ-25) | Xem kỳ và dòng; cột cờ (`edited`, `backfilled`, `late_entry`); xuất file chạy nền | BR22, BR23; xuất một khách một tháng dưới 1 phút (NFR) |
| RPT-02 | Chốt kỳ có phiên bản | `settlement`: chụp toàn bộ dòng thành JSONB, checksum SHA-256 trên JSON chuẩn hoá; `statement_versions` bất biến (quyền DB); đề nghị và duyệt mở lại (BR-25, kiểm cả ở DB); so sánh phiên bản theo từng `orderId` | Lịch sử phiên bản; màn hình so sánh hai phiên bản | BR24, BR25; luồng Playwright số 9 |
| RPT-03 | Báo cáo vận hành cơ bản | `reporting`: view chỉ đọc trong schema `reporting`; `JdbcClient`; `percentile_cont` cho trung vị và phân vị 90; xuất Excel bằng POI | Apache ECharts + antd `Table`; lọc theo ngày, xe, tài xế, khách | Công thức chỉ số (chốt ở M1) trên dữ liệu giả lập 1 năm |

---

## 5. Các cơ chế dùng chung

| Cơ chế | Cách làm trong mã | Dùng ở |
|---|---|---|
| Nhật ký thao tác (BR-30) | Use case phát `AuditRecord(action, entityType, entityId, before, after, reason)`, kiểu này định nghĩa trong `shared`. Phân hệ `audit` nhận bằng `@EventListener` **đồng bộ**, ghi `audit_log` **trong cùng giao dịch**: ghi nhật ký lỗi thì thay đổi cũng bị huỷ. Cách này giữ đúng bảng phụ thuộc ở tab 1 (`audit` chỉ gọi `shared`, không phân hệ nào gọi thẳng `audit`). | Mọi chức năng có ghi dữ liệu |
| Khoá lạc quan | `@Version` trên aggregate; client gửi lại `version` đã đọc; lệch thì 409 `VERSION_CONFLICT` | Mọi màn hình sửa |
| Chống gửi trùng | Bộ lọc `Idempotency-Key` + `shared.idempotency_keys` (24 giờ) cho POST tạo mới; sự kiện tài xế dùng `eventId` | ORD-01, DSP-01, tạo danh mục, `events:batch` |
| Thời gian | `Clock` được tiêm vào, lưu UTC; ngày nghiệp vụ theo `Asia/Ho_Chi_Minh`; ArchUnit cấm `Instant.now()` | Mọi BR có ngày giờ |
| ID và mã hiển thị | `IdGenerator` (UUIDv7); `CodeGenerator` dùng bảng `shared.code_counters` | Mọi aggregate |
| Lỗi nghiệp vụ | `BusinessRuleViolation(code, details)` → `ProblemDetail` có `errors[]` | Mọi BR |
| File | `FileStorage` (S3 / thư mục tạm khi kiểm thử): URL ký sẵn cho PUT và GET, kiểm checksum | MDM-02, DRV-05, RPT-01, xuất file |
| Tham số | `SettingsApi.get(SettingKey<T>)` có cache Redis | Mọi BR có ngưỡng |
| Cache | Spring Cache + Redis; danh sách và quy tắc ở mục 2.7 | Danh mục, tham số, tìm địa chỉ |
| Cập nhật trực tiếp | Một `SseHub` trong `shared` nhận tin sau khi giao dịch commit, phát qua Redis pub/sub kênh `tms:{env}:sse` để máy chủ nào đang giữ kết nối của người dùng cũng gửi được (mức A chỉ có một máy, nhưng chạy cùng một đường mã) | DSP-03, TRK-01 |

---

## 6. Lộ trình mở rộng theo công nghệ

| Dấu hiệu | Thay đổi | Mã nguồn |
|---|---|---|
| Sau 6–12 tháng, hoặc bộ nhớ thường xuyên > 85%, hoặc DB > 20 GB | Mức B: PostgreSQL chuyển sang RDS; đổi `DB_URL` | Không đổi |
| Cần dự phòng cao, mở cho khách ngoài | Mức C: 2 máy chủ sau ALB, RDS Multi-AZ, Redis chuyển sang ElastiCache. Cache, tin SSE và watcher Casbin đã đi qua Redis từ mức A | Chỉ đổi `DB_URL`, `REDIS_URL` |
| Gửi SMS, Zalo, webhook | Modulith externalization → Amazon SQS | Thêm `@Externalized` trên sự kiện |
| Báo cáo nặng làm chậm thao tác | Bản sao đọc của RDS cho `reporting` | Thêm một `DataSource` |
| Nhiều công ty dùng chung (PTN-01) | Row-Level Security theo `company_id`; Casbin đã có miền = `company_id` | Thêm chính sách RLS; chính sách Casbin theo từng công ty |
| Vài trăm xe trở lên | Tách `tracking` thành dịch vụ riêng, nhận qua SQS | Giới hạn trong một phân hệ |
| Ứng dụng Android/iOS | Endpoint cấp token cho client cài đặt; dùng lại toàn bộ API tài xế và chính sách Casbin | Thêm xác thực, không đổi phân quyền |
| Quy tắc phân quyền theo thuộc tính (ví dụ khách hàng chỉ xem đơn của mình ở giai đoạn 3) | Mở rộng mô hình Casbin sang ABAC cho các trường hợp kiểm từng đối tượng; lọc danh sách vẫn bằng SQL | Thêm matcher và chính sách |

---

## 7. Những gì không dùng và vì sao

**Redis có dùng**: làm cache chính và kênh tin giữa các máy chủ (ADR-20, mục 2.7). Bảng dưới chỉ liệt kê những công nghệ không dùng. Những thứ Redis không giữ (phiên, khoá việc, outbox, giới hạn gọi, chính sách quyền) đã giải thích ở mục 2.7.

| Không dùng | Lý do |
|---|---|
| Keycloak hoặc máy chủ xác thực riêng | Thêm một hệ thống phải vận hành, sao lưu, vá lỗi; đăng nhập bằng số điện thoại và phiên cookie đã đủ. Xem xét lại khi cần đăng nhập một lần với hệ thống của khách |
| OPA, OpenFGA, Cerbos (dịch vụ phân quyền riêng) | jCasbin chạy ngay trong ứng dụng, không thêm mạng hay container; quy mô vài trăm dòng chính sách |
| Caffeine (cache trong từng tiến trình), cache hai tầng | Đã chọn Redis làm cache dùng chung cho mọi máy chủ (ADR-20). Ở quy mô này, cache hai tầng phức tạp hơn lợi ích |
| `LISTEN/NOTIFY` của PostgreSQL để báo tin giữa các máy chủ | Đã dùng Redis pub/sub cho watcher Casbin và tin SSE (ADR-20, ADR-21) |
| Kafka, RabbitMQ | Outbox của Modulith đủ cho quy mô này; về sau đẩy sang SQS (ADR-04) |
| Kubernetes, ECS | Chi phí và độ phức tạp cao hơn nhiều so với một EC2 chạy Docker Compose (ADR-10) |
| WebSocket, GraphQL | Luồng chỉ một chiều nên SSE đủ (ADR-12); REST + OpenAPI cho phép sinh client có kiểu |
| React Native hoặc Flutter ngay từ đầu | PWA đáp ứng giai đoạn 1 (ADR-05); API đã sẵn sàng cho ứng dụng cài đặt sau này |
| Elasticsearch | `pg_trgm` đủ cho tìm theo mã, mã tham chiếu, tên |
| Lombok, MapStruct | Đặc tả cấm Lombok; `record` + hàm chuyển đổi viết tay đủ rõ |

---

## 8. Việc kéo theo

1. **ADR đã viết:**
   - ADR-18: jCasbin.
   - ADR-19: Maven và giao diện build tĩnh.
   - ADR-20: Redis.
   - ADR-21: Casbin JDBC adapter và watcher Redis.
   - ADR-22: dữ liệu xuyên phân hệ chép lúc xảy ra hoặc mang theo sự kiện (từ Đ-07, Đ-24).
   - ADR-23: bốn đánh dấu quyền cho use case (từ Đ-25).
   - ADR-24: sự kiện giữa phân hệ đặt trong `shared.events`, để nghe sự kiện không tạo vòng phụ thuộc (từ Đ-28).
   - ADR-25: adapter Casbin tự viết trên `JdbcClient` thay `jdbc-adapter` (từ Đ-32).
   - ADR-01 đến ADR-17 của bản đặc tả đã có file đầy đủ trong `docs/adr/`.
2. **Đính chính tương ứng:**
   - Đ-20: thay `@PreAuthorize` bằng Casbin.
   - Đ-21: sửa lệnh, cấu trúc repo và CI.
   - Đ-22, Đ-23: Redis, `casbin_rule`.
   - Đ-24: ranh giới phân hệ và sự kiện mới.
   - Đ-25: bốn đánh dấu quyền, `SYSTEM` không phải vai trò Casbin, đường dẫn `/p/`.
   - Đ-26: endpoint bổ sung.
   - Đ-27: `driver_user_id` chép vào chuyến, cách trả cảnh báo khi gán, DDL `code_counters`.
   - Đ-28: vòng phụ thuộc do nghe sự kiện.
   - Đ-29: sự kiện `StopTaskChanged` cho trạng thái đơn, `CHECK` còn thiếu, toạ độ tại thao tác ở `event_locations` (24 tháng).
   - Đ-32: adapter Casbin tự viết (ADR-25).
3. **Đợt 0:**
   - Ghim phiên bản các thư viện mới.
   - Kiểm tra jCasbin, springdoc, Hibernate Spatial, Bucket4j chạy với Java 25 + Spring Boot 4.1.
   - Chọn thư viện Web Push (ADR-16).
   - Dựng adapter Casbin (ADR-25), `RedisPolicyWatcher`, việc so phiên bản chính sách, `PermissionChecker`, `@RequiresPermission` và quy tắc ArchUnit **trước** khi có use case đầu tiên. Nếu làm sau thì phải gắn lại cho từng use case.
   - Thêm container Redis vào `infra/compose.local.yaml` và `compose.yaml`; ảnh đã chọn là `redis:8` (ADR-20, Đ-30).
4. **Đợt 6:** chốt thư viện PDF (ADR-17) với mẫu bảng kê và mẫu giấy vận tải đã duyệt.
