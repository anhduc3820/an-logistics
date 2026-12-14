# Đánh giá tổng thể dự án TMS sau P00…P17

- Ngày: 2026-12-13
- Phạm vi: nhánh `master` tại `25f2084` (sau PR #86)
- Cách làm: rà bằng các phép kiểm có hệ thống (grep, đối chiếu tab đặc tả, đo diff các PR đã merge). Không đọc hết từng dòng của ~44.000 dòng Java và không chạy lại build hay test.

## Kết luận chung

Mã bám đặc tả và công nghệ rất sát. Điểm yếu nằm ở quy trình (kích thước PR) và phần kiểm chứng trên môi trường chạy thật (E2E, compose cục bộ, AWS).

## 1. Những gì đã bám plan và công nghệ

| Hạng mục | Kết quả kiểm |
| --- | --- |
| Stack | Đúng ADR: Spring Boot 4.1.3, Spring Modulith, Maven (ADR-19), jCasbin (ADR-18), ShedLock, Bucket4j-PostgreSQL, openhtmltopdf (ADR-17), springdoc, jqwik, ArchUnit. Không có Gradle hay Lombok, không dùng `@PreAuthorize` (method security tự viết theo 4 đánh dấu, `shared/infrastructure/MethodSecurityConfig.java`). |
| Ranh giới module | Các lời gọi `*Api` giữa module khớp **từng dòng** với bảng phụ thuộc ở `docs/01-kien-truc.md`. Không có SQL nào đọc schema của module khác. FK chéo schema duy nhất (`identity.user_sessions` → `identity.users`) nằm cùng schema `identity`, khớp DDL trong `docs/dinh-chinh-dac-ta.md`. |
| Quy ước Java | Không có `Instant.now()` trần (đều qua `Clock`). `@Transactional` chỉ nằm trong `application/`. Không còn TODO hay FIXME. Không log số điện thoại, toạ độ, mật khẩu hay token. |
| API | 140 handler REST và đủ 140 `@UseCaseEndpoint`. `PUT` chỉ dùng cho cập nhật CRUD, đúng tab 4. Đổi trạng thái dùng `POST /…/{verb}`. |
| DB (47 migration) | Dùng `timestamptz`, `numeric`, `geography(Point,4326)`, `text` + CHECK. Không có PG enum, không có `serial`. `real` chỉ xuất hiện ở `accuracy_m` và `speed_kmh`, đúng như DDL ở tab 3. Bảng append-only (`driver_events`, `audit_log`, `statement_versions`) không có UPDATE hay DELETE nào. |
| Sự kiện | 48 record trong `shared.events.<module>` (ADR-24), 52 `@ApplicationModuleListener`. Soi mẫu listener ở `tracking` thì thấy idempotent bằng `on conflict`. |
| Test backend | 213 file test, 65 file `*IT`. Cả 30 BR đều có test mang mã BR (ít nhất 3 test mỗi BR). Có đủ `EndpointPermissionIT`, `CasbinMultiInstanceIT`, `ModularityTests`, jqwik cho máy trạng thái chuyến và lô sự kiện tài xế. JaCoCo chặn độ phủ `domain/`. |
| Frontend | Không có `any`, không có `dangerouslySetInnerHTML`, không gõ cứng chuỗi tiếng Việt trong JSX. Gọi API qua `packages/api-client`. `fetch` trần chỉ có một chỗ (`BackfillDialog.tsx`), là PUT lên URL S3 đã ký sẵn, đúng thiết kế. |
| CI | 7 job PR: IT trên PostGIS và Redis thật, kiểm `api/openapi.yaml`, oasdiff, mã sinh api-client, gitleaks, Semgrep, Trivy, Terraform test, shellcheck, actionlint, hadolint, chạy thử ảnh `tms-app` với `tms-postgres` và Redis. |

## 2. Điểm cần cải thiện, xếp theo mức độ

### 2.1 Adapter giả luôn được nạp, kể cả trên prod (rủi ro cao)

`notification/infrastructure/InMemoryPushSender.java` và `masterdata/infrastructure/FakeGeocodingProvider.java` gắn `@Component` mà không có điều kiện nào. Nếu ADR-16 (Web Push) và ADR-15 (geocoding) chưa chốt mà vẫn phát hành, thông báo đẩy sẽ **bị nuốt mất mà không báo lỗi gì**.

Đề xuất: gắn `@ConditionalOnProperty` giống `tracking/infrastructure/SimulatedPositionProvider.java`, và cho app dừng ngay khi khởi động ở profile `aws` nếu đang dùng adapter giả.

### 2.2 10 luồng E2E bắt buộc chưa từng chạy

`frontend/e2e/` đã có 12 spec nhưng CI không chạy Playwright và máy dev không có Docker. Hầu hết các mục còn mở của P08…P17 là "chờ stack thật".

Đề xuất: CI đã có Docker và đã dựng được app + postgres + redis, nên không cần đợi AWS. Thêm một job dựng stack (compose cục bộ hoặc ảnh `tms-app`), seed bằng `ops/seed/`, chạy Playwright và lưu report khi lỗi. Cùng job đó cũng kiểm luôn được `infra/compose.local.yaml`, thứ cũng chưa ai chạy thử.

### 2.3 PR quá lớn so với quy ước

Quy ước là mỗi task một PR, dưới ~400 dòng. Từ P04 trở đi, mỗi phase dồn vào một PR. Số dòng thêm, chưa tính docs, `api/openapi.yaml` và mã sinh:

| PR | Dòng thêm | File |
| --- | --- | --- |
| #71 (P15) | ~10.900 | 125 |
| #53 (P05) | ~9.800 | 135 |
| #64 (P08) | ~8.900 | 81 |
| #54 (P06) | ~8.700 | 70 |
| #65 (P09) | ~8.200 | 147 |
| #69 (P13) | ~7.400 | 98 |
| #67 (P11) | ~6.900 | 71 |

Với PR cỡ này, việc chủ dự án đọc duyệt gần như chỉ còn trên danh nghĩa.

Đề xuất: từ giờ quay lại mỗi task một PR, hoặc ít nhất commit tách theo task để duyệt từng commit.

### 2.4 Giới hạn chi nhánh cho đơn và chuyến chưa có

`order/application/SearchOrdersUseCase.java` truyền `AccessScope.company(...)` cứng, nên mọi người có `order.read` đều thấy đơn của mọi chi nhánh, trái với tab 7 § Quyền. Mục này đã có trong bảng điểm chặn của `docs/plan/README.md`.

Đề xuất gỡ mà không vi phạm ranh giới module: lúc đăng nhập, `identity` ghi danh sách `branchIds` vào principal trong session, rồi `CompanyContext` ở `shared` đọc ra và dựng `AccessScope.withBranches(...)`. Như vậy `order` và `dispatch` không phải gọi `identity`. Việc này cần chủ dự án chốt thành một Đ-xx mới.

### 2.5 Vài điểm nóng về độ phức tạp

| File | Dòng |
| --- | --- |
| `dispatch/infrastructure/TripStore.java` | 1.181 |
| `order/infrastructure/OrderStore.java` | 826 |
| `settlement/infrastructure/StatementStore.java` | 627 |
| `dispatch/application/DriverStopActions.java` | 587 |

Đề xuất: tách theo nhóm truy vấn (đọc bảng điều phối, ghi chuyến, truy vấn phía tài xế) trước khi vào giai đoạn 2.

### 2.6 Test frontend mỏng

| Gói | File mã | File test |
| --- | --- | --- |
| `apps/admin` | 84 | 12 |
| `apps/driver` | 61 | 14 |
| `packages/*` | 19 | 4 |

Chưa đặt ngưỡng coverage cho Vitest. Đề xuất: ít nhất phủ các form Zod và các hook đổi trạng thái (huỷ đơn, gán xe, chốt kỳ), rồi đặt ngưỡng tối thiểu.

### 2.7 Việc vặt

- Nhiều chỗ gọi `query.refetch()` thủ công sau mutation (`DispatchBoardPage`, `WorkItemsPanel`, `CorrectionsPage`…) trong khi nơi khác đã dùng `invalidateQueries`. Nên thống nhất theo query key.
- 317 lớp `public` trong các package nội bộ (`domain/`, `application/`, `infrastructure/`, `web/`), phần lớn là use case vì `web/` cần gọi. Có thể chấp nhận, nhưng nên ghi rõ thành quy ước để khớp câu "package-private mặc định" ở tab 1.
- CLAUDE.md đã cũ ở vài chỗ: vẫn ghi "Đ-01…Đ-33" trong khi đã có Đ-45, và nhắc `ops/monthly-report` nhưng thư mục này không tồn tại.

## 3. Việc còn chờ chủ dự án

- P03: `terraform apply`, triển khai và khôi phục thử theo `docs/runbooks/aws-first-apply.md`.
- Đ-45: cách xoá ảnh S3 quá hạn khi khách có hạn lưu riêng.
- ADR-08 (API GPS), ADR-15 (geocoding), ADR-16 (Web Push).
- File Excel mẫu để nhập dữ liệu ban đầu, mẫu bảng kê khách duyệt.
- Đối chiếu NĐ 158/2024 (giấy vận tải) và Luật 36/2024/QH15 (`license_class_rules`).
- 68 câu khảo sát chưa có câu trả lời.

Các mục 2.1 và 2.4 nên xử lý xong **trước khi phát hành prod**.

## 4. Thứ tự đề xuất

1. Khoá adapter giả theo cấu hình và chặn ở profile `aws` (mục 2.1). PR nhỏ.
2. Job Playwright E2E trên CI (mục 2.2).
3. Chốt Đ-xx và làm giới hạn chi nhánh qua principal (mục 2.4).
4. Quay lại PR theo task cho giai đoạn tiếp theo (mục 2.3).
5. Tách các Store lớn, bổ sung test frontend, dọn CLAUDE.md (mục 2.5–2.7).
