# 9. Quy chuẩn phát triển & kiểm thử

Một repo duy nhất chứa máy chủ, hai giao diện, hạ tầng và tài liệu. Quy chuẩn dưới đây áp dụng như nhau cho người và AI agent; phần lớn được công cụ kiểm tra tự động trong CI để không phụ thuộc vào trí nhớ.

## Cấu trúc repo

```
tms/
├─ AGENTS.md                 # hướng dẫn cho AI agent (cuối tab này)
├─ README.md                 # chạy dự án trên máy trong 10 phút
├─ docs/                     # bản Markdown của bộ tài liệu này, adr/, runbooks/
├─ api/openapi.yaml          # hợp đồng API, sinh từ mã, commit cùng thay đổi
├─ backend/                  # Maven (pom.xml, mvnw), Spring Boot, một module (Đ-21)
│  └─ src/main/java/vn/anlogistics/tms/<phân hệ>/
├─ frontend/                 # pnpm workspace; mỗi app build ra file tĩnh (dist/), Caddy phục vụ
│  ├─ apps/admin/            # web điều phối & quản trị
│  ├─ apps/driver/           # ứng dụng tài xế (PWA)
│  ├─ packages/api-client/   # kiểu sinh từ openapi.yaml + client
│  ├─ packages/ui/           # theme, thành phần dùng chung, nhãn tiếng Việt
│  └─ packages/domain/       # mã trạng thái, nhãn hiển thị, định dạng số/ngày, mẫu giấy vận tải
├─ infra/                    # Terraform, compose.yaml, compose.local.yaml, Caddyfile, bootstrap.sh
├─ ops/                      # script vận hành: monthly-report, seed, restore-check
└─ .github/workflows/
```

## Quy ước máy chủ (Java)

- Java 25: `record` cho DTO, command, sự kiện, value object; `sealed interface` cho kết quả có nhiều dạng; không dùng Lombok.
- Annotation null của JSpecify (`@NullMarked` theo package); mặc định không null.
- Lớp để `package-private` trừ khi là API công khai của phân hệ. Tiêm phụ thuộc qua constructor.
- Thời gian lấy từ `Clock` được tiêm vào, không gọi `Instant.now()` trực tiếp, để kiểm thử được quy tắc theo ngày giờ. Ngày nghiệp vụ tính theo `ZoneId.of("Asia/Ho_Chi_Minh")`.
- `@Transactional` chỉ ở tầng `application/`. Domain không import Spring.
- Mỗi use case có đúng một đánh dấu quyền: `@RequiresPermission(Permission.X)` (Casbin quyết định), `@AuthenticatedOnly`, `@PublicEndpoint` hoặc `@SystemOnly` (ADR-23, Đ-20, Đ-25). Không dùng `@PreAuthorize`. ArchUnit nhận biết use case theo Đ-32.
- Lỗi nghiệp vụ ném `BusinessRuleViolation(code, details)`; một `@RestControllerAdvice` chuyển thành Problem Details. Không trả lỗi bằng `null` hay boolean.
- Truy vấn danh sách và báo cáo viết SQL rõ ràng bằng `JdbcClient` và trả về `record`; không tải entity JPA rồi lọc trong bộ nhớ.
- Cache qua Spring Cache + Redis; không cache dữ liệu cá nhân hay dữ liệu thay đổi liên tục (ADR-20).
- Định dạng mã bằng Spotless (palantir-java-format, `spotless-maven-plugin`); build lỗi nếu sai định dạng.

## Quy ước giao diện (TypeScript)

- `strict: true`, cấm `any` (ESLint), cấm `dangerouslySetInnerHTML`.
- Dữ liệu từ máy chủ qua TanStack Query; không chép dữ liệu máy chủ vào state cục bộ. State giao diện đơn giản dùng `useState`; chỉ thêm thư viện state khi thật sự cần.
- Biểu mẫu: React Hook Form + Zod; schema Zod có cùng giới hạn với kiểm tra ở máy chủ, nhưng máy chủ vẫn là nơi quyết định.
- Gọi API chỉ qua `packages/api-client` (sinh từ `openapi.yaml`); không tự viết kiểu dữ liệu trùng với API.
- Chữ hiển thị nằm trong file `vi.ts` của từng tính năng, không viết cứng trong JSX. Nhãn trạng thái lấy từ `packages/domain`.
- Ngày giờ hiển thị theo giờ Việt Nam, định dạng `dd/MM/yyyy HH:mm`; số theo kiểu Việt Nam (`8.450,5 kg`).
- ESLint + Prettier; chạy tự động trước khi commit (lefthook).
- Lần tải đầu của web văn phòng không quá 600 KB nén gzip (chủ dự án, 2026-12-26); CI báo lỗi khi vượt (`infra/ci/first-load-size.mjs`). Trang dùng thư viện lớn thì tải khi mở bằng `lazyRouteComponent`.

## Git và pull request

- Trunk-based: nhánh ngắn từ `master` (nhánh chính của repo, Đ-30), tên có mã chức năng: `feat/DSP-02-assign-checks`, `fix/DRV-09-duplicate-event`.
- Commit theo Conventional Commits, ghi mã: `feat(dispatch): DSP-02 chặn gán xe quá tải (BR-07)`.
- Mỗi pull request một mục đích, dưới khoảng 400 dòng thay đổi (không tính mã sinh tự động). Mẫu PR có: mã chức năng/BR, ảnh chụp màn hình nếu đổi giao diện, migration có hay không, tab tài liệu đã cập nhật.
- Làm một mình vẫn dùng pull request để CI kiểm tra và có lịch sử. Mã do AI agent viết phải được người đọc lại trước khi merge, nhất là phần quyền, migration và đồng bộ.

## Chiến lược kiểm thử

Phần quan trọng nhất cần kiểm thử kỹ là quy tắc nghiệp vụ (tab 2), quyền (tab 7) và đồng bộ khi mất sóng (tab 5), vì lỗi ở ba chỗ này làm sai số liệu đối soát hoặc lộ dữ liệu. Giao diện được kiểm thử theo luồng chính, không theo từng thành phần. Toàn bộ kiểm thử máy chủ chạy bằng `./mvnw verify`: Surefire chạy kiểm thử đơn vị, Failsafe chạy kiểm thử tích hợp (`*IT`).

| Tầng | Công cụ | Phạm vi | Yêu cầu |
| --- | --- | --- | --- |
| Quy tắc nghiệp vụ | JUnit 5, AssertJ | `domain/` của mọi phân hệ; mỗi BR ít nhất một ca đúng và một ca vi phạm, tên chứa mã (`BR07_blocksOverCapacity`) | Độ phủ dòng `domain/` ≥ 90% (JaCoCo chặn build) |
| Máy trạng thái, đồng bộ | jqwik (kiểm thử theo thuộc tính) | Sinh ngẫu nhiên chuỗi sự kiện, gửi lặp, đảo thứ tự: kết quả cuối phải giống nhau và không có sự kiện mất | Bắt buộc cho `execution` |
| Use case, repository, migration | Spring Boot Test + Testcontainers (`postgis/postgis:18-3.6`, Redis, RustFS thay S3 (Đ-30)) | Giao dịch, ràng buộc cơ sở dữ liệu, truy vấn SQL | Chạy trong mọi PR |
| Phân hệ và sự kiện | `@ApplicationModuleTest`, Scenario API của Spring Modulith | Phát sự kiện đúng, nơi nhận xử lý đúng và idempotent | Mỗi sự kiện ở tab 4 |
| Kiến trúc | `ApplicationModules.verify()`, ArchUnit | Ranh giới phân hệ theo bảng Đ-24, đồ thị phụ thuộc không có vòng; sự kiện giữa phân hệ chỉ do phân hệ chủ phát (`shared.events.<phân hệ>`, ADR-24); `domain/` không import Spring; mỗi use case có đúng một đánh dấu quyền; không gọi `Instant.now()` | Chạy trong mọi PR |
| Quyền | Kiểm thử chính sách Casbin (không cần HTTP); REST Assured, bảng tham số sinh từ ma trận quyền | Ma trận 5 vai trò × 32 quyền; mọi endpoint × mọi vai trò: 2xx / 403 / 404 đúng mong đợi; bốn ca nhiều máy chủ ở ADR-21 | Bắt buộc, không được bỏ qua |
| Hợp đồng API | oasdiff | Không có thay đổi phá vỡ trong `v1` (ngoại lệ liệt kê từng dòng ở `api/oasdiff-err-ignore.txt`, mỗi ngoại lệ cần chủ dự án duyệt) | Chạy trong mọi PR |
| Giao diện đơn vị | Vitest + Testing Library, `fake-indexeddb` | Hàng chờ đồng bộ, xử lý ảnh, hàm định dạng, biểu mẫu phức tạp | Bắt buộc cho bộ đồng bộ. `pnpm test` đo độ phủ và lỗi khi thấp hơn ngưỡng trong `vite.config.ts`: `sync`, `db`, `trips` của ứng dụng tài xế; các trang có biểu mẫu của web điều phối. Ngưỡng là mức đo được, chỉ tăng. Chạy một file: `npx vitest run <file>` |
| Đầu cuối | Playwright | Luồng điều phối trên màn hình máy tính; luồng tài xế trên màn hình điện thoại giả lập, có ngắt mạng giữa chừng | 10 luồng chính bên dưới |
| Tải | k6 | 60 tài xế gửi sự kiện, 15 người dùng web, 30 xe gửi vị trí mỗi 15 giây, trong 1 giờ | p95 API < 300 ms, không lỗi; chạy trước M6 trên máy giống mức A |

10 luồng đầu cuối bắt buộc:

1. Tạo đơn hai điểm giao, tách đơn, tìm lại đơn theo mã tham chiếu.
2. Lập chuyến, gán xe quá tải bị chặn, gán xe đúng thì gửi được.
3. Tài xế nhận chuyến, mở giấy vận tải khi đang ở chế độ máy bay (Đ-18), bắt đầu, làm hết các điểm với đủ bằng chứng, kết thúc chuyến.
4. Như luồng 3 nhưng mất mạng từ điểm 2 đến hết chuyến, sau đó có mạng lại.
5. Điều phối huỷ một điểm trong lúc tài xế mất mạng và đã làm xong điểm đó: sinh việc cần xử lý, không mất dữ liệu.
6. Giao thiếu một dòng hàng; giao thất bại rồi tạo đơn trả hàng; khách hẹn lại.
7. Xe hỏng giữa đường, chuyển các điểm còn lại sang xe khác.
8. Chuyến xe thuê ngoài và nhập bù xuất hiện đúng trên bảng kê với cờ.
9. Chốt kỳ, thử sửa đơn thuộc kỳ bị chặn; đề nghị mở lại, Ban giám đốc duyệt, chốt lại ra phiên bản 2.
10. Giấy tờ xe hết hạn: xe biến mất khỏi danh sách đủ điều kiện, có thông báo.

### Kiểm thử đua

Quy tắc dựa vào khoá phải có kiểm thử chạy hai giao dịch cùng lúc; nếu không, bỏ khoá đi mà không kiểm thử nào báo lỗi. Dùng `ConcurrentTransactions` trong lớp `*IT`: mỗi `start` chạy use case trong một giao dịch trên luồng riêng và giữ giao dịch mở tới khi kiểm thử gọi `commit()`, nên thứ tự luôn cố định và không cần `sleep`. `awaitWorkedOrBlocked()` trả `true` khi giao dịch kia đang đợi khoá (đọc từ `pg_blocking_pids`). Mẫu đầy đủ: `PlanningRaceIT`.

```java
var first = parallel.start(actor, () -> assignTrip.handle(assignment(one, vehicle, driver)));
first.awaitWorked();                                  // đã gán, chưa commit
var second = parallel.start(actor, () -> assignTrip.handle(assignment(two, vehicle, driver)));
assertThat(second.awaitWorkedOrBlocked()).isTrue();   // đang đợi khoá xe và tài xế
first.commit();
assertThatThrownBy(second::commit).isInstanceOf(BusinessRuleViolation.class);
```

## Dữ liệu giả lập

Script `ops/seed` sinh dữ liệu có hình dạng giống thật: 30 xe (5 loại), 60 tài xế, 40 khách hàng, 300 địa điểm quanh TP.HCM và các tỉnh lân cận, 250 chuyến/ngày, vị trí theo tuyến đường thật. Chế độ `--days=365` sinh đủ một năm để kiểm tra hiệu năng truy vấn và bảng kê. Dữ liệu giả không chứa số điện thoại hay tên người thật. `SimulatedPositionProvider` (tab 6) chạy xe giả trên `staging` để demo bản đồ.

## Definition of Done

Một chức năng chỉ được coi là xong khi:

- [ ] Đáp ứng tiêu chí nghiệm thu đã duyệt ở M1 cho mã chức năng đó
- [ ] Mọi BR liên quan có kiểm thử tự động và đang xanh
- [ ] Endpoint mới có kiểm thử quyền cho mọi vai trò
- [ ] Thay đổi dữ liệu nghiệp vụ có ghi nhật ký thao tác
- [ ] `openapi.yaml`, migration và tab tài liệu liên quan đã cập nhật trong cùng PR
- [ ] Chạy đúng trên `staging` với dữ liệu giả; giao diện tài xế đã thử trên một máy Android và một iPhone thật
- [ ] Không còn cảnh báo mức High từ Semgrep, Trivy (riêng ảnh `tms-postgres` chỉ tính lỗ hổng đã có bản vá; tab 7, Đ-33)
- [ ] Chữ hiển thị bằng tiếng Việt đã được đọc lại, không còn thuật ngữ kỹ thuật

## Nội dung file `AGENTS.md`

AI agent đọc file này đầu tiên khi làm việc trong repo. Giữ ngắn; chi tiết nằm trong `docs/`. Nội dung đã cập nhật theo Đ-20, Đ-21, Đ-22, Đ-24, Đ-25 và nằm ở [`AGENTS.md`](../AGENTS.md) ở gốc repo.
