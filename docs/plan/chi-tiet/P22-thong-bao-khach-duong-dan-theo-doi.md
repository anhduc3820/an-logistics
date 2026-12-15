# P22 · Thông báo cho khách và đường dẫn theo dõi đơn – Kế hoạch chi tiết

> **For agentic workers:** REQUIRED SUB-SKILL: dùng superpowers:executing-plans để làm từng task. Bước dùng ô đánh dấu (`- [ ]`).

**Trạng thái:** bản nháp chờ chủ dự án duyệt (2026-12-15). Chưa viết mã.

**Goal:** Mỗi đơn có một trang theo dõi công khai `/t/{code}`; khách hàng hợp đồng nhận email khi đã lấy hàng, đã giao, giao không được, bảng kê tháng sẵn sàng; điều phối sao chép đường dẫn dán vào Zalo/WeChat.

**Architecture:** Phân hệ `notification` giữ **bản chiếu** của đơn (`tracked_orders`) dựng từ sự kiện (ADR-22), nên trang theo dõi không gọi `order`, `dispatch`, `execution`. Duy nhất một lời gọi trực tiếp mới: `notification → tracking` đọc vị trí mới nhất của xe (ADR-28). Gửi ngoài qua `OutboundMessageSender` (bản giả lập, `SesEmailSender`, sau này `ZaloZnsSender`). Trang HTML dựng ở máy chủ bằng Thymeleaf (đã có trong `pom.xml`).

**Tech Stack:** Java 25, Spring Boot 4.1, Spring Modulith, Thymeleaf, AWS SDK v2 (SES v2), Flyway, Terraform (mock provider), React 19 + antd 6.

## Global Constraints

- `notification` chỉ được gọi `identity`, `tracking` (chỉ đọc vị trí), `settings` (`docs/01-kien-truc.md:56`). Cần thêm `"tracking"` vào `allowedDependencies` ở `notification/package-info.java`; `tracking` chỉ gọi `fleet`, `settings` nên không vòng.
- Mọi dữ liệu khác xuyên phân hệ đi bằng sự kiện trong `shared.events.<phân hệ phát>` (ADR-24). Thêm trường vào sự kiện cũ là thay đổi cộng thêm, tăng `schemaVersion` nơi sự kiện có.
- `/t/{code}` là `@PublicEndpoint`, giới hạn 30 lần/phút/IP, mã ≥ 128 bit; hết hạn, thu hồi, không tồn tại đều **cùng một 404**. Không ghi mã vào log (Caddy đã bỏ trường này cho `/p/`).
- Không log email, số điện thoại, URL ký sẵn ở dạng đầy đủ. Không cache dữ liệu cá nhân ở Redis.
- Quyền: không thêm mã. Theo `docs/04-api-su-kien.md:110-113`: `order.read`/`order.write`, `masterdata.read`/`masterdata.write`.
- Nghiệp vụ thay đổi có `AuditRecord` (BR-30): bật/tắt thông báo của khách, thu hồi đường dẫn.
- `./mvnw verify`, `pnpm verify`, `bash infra/tests/terraform-check.sh` xanh; `api/openapi.yaml` lấy từ file CI in ra (máy này không Docker); migration mới, không sửa migration cũ.

## Căn cứ

| Việc | Trích dẫn |
| --- | --- |
| Đ-47: sự việc gửi, `/t/{code}`, vị trí xe, ảnh, dữ liệu, DDL 4 bảng, giữ 12 tháng | `docs/dinh-chinh-dac-ta.md:1975-2033` |
| ADR-28: SES, ZNS, không WeChat, chiều gọi `notification → tracking` | `docs/adr/ADR-28-thong-bao-ra-ngoai-email-zalo-zns.md` |
| Phân hệ `notification` và phụ thuộc | `docs/01-kien-truc.md:56` |
| Bảng thuộc `notification`, quyền xoá của `tms_app` | `docs/03-co-so-du-lieu.md:369,407` |
| API `/tracking-links`, `/outbound-messages`, `/customers/{id}/notification-settings` | `docs/04-api-su-kien.md:110-113` |
| `GET /t/{code}`, ảnh `/t/{code}/photos/{n}` (302 tới URL ký sẵn) | `docs/04-api-su-kien.md:150`, đường dẫn ngoài `/api`: `:16` |
| `OutboundMessageSender`, gửi bất đồng bộ, idempotent, không log email | `docs/06-tich-hop-ben-ngoai.md:73-75` |
| Dữ liệu hiện công khai, rà pháp chế | `docs/07-bao-mat.md:92,114` |
| Caddy `/t/*` | `docs/08-ha-tang-van-hanh.md:78` |
| Khoá `tracking_link.expire_days = 7` | `docs/dinh-chinh-dac-ta.md:519` |
| Đ-25: mẫu `@PublicEndpoint` và `/p/{code}` | `docs/dinh-chinh-dac-ta.md:1101-1125`; mã mẫu `settlement/application/ResolvePhotoLinkUseCase.java`, `PhotoLinkRateLimiter` |
| Thuật ngữ `TrackingLink`, `OutboundMessage` | `docs/02-nghiep-vu.md:25-26` |

## Hiện trạng và khảo sát (2026-12-15)

1. `notification` hiện chỉ có Web Push và danh sách thông báo (PLT-03); `TrackingApi` là interface rỗng.
2. `OrderCreated` có `code`, `type`, `customerId` nhưng **chưa có các điểm** (loại, thứ tự, tên địa điểm, khung giờ); `OrderUpdated` chỉ có `reasonCode`. Cả hai phải thêm điểm. `OrderCreated` phát ở 4 nơi: `OrderCreationService`, `OrderReturnService`, `SplitOrderUseCase` (và định kỳ qua `OrderCreationService`); `OrderUpdated` ở 3 nơi (`UpdateOrderUseCase`, `RescheduleOrderUseCase`, `OrderReturnService`).
3. `StopTaskCompleted` đã mang `proofs [{proofId, kind, s3Key}]`, `arrivedAt`, `completedAt`, `orderPointId`, `status`: đủ cho ảnh giao hàng và giờ đến/xong. Chưa có `TripStopPlanChanged`, `CustomerNotificationSettingsChanged`; `PeriodClosed` chưa có `customerId`.
4. `OrderStatusChanged`, `OrderCompleted`, `OrderCancelled` đã có; Đ-47 nói `notification` nhận thêm các sự kiện này, hiện chưa ai nghe.
5. `tracking` có vị trí mới nhất của xe (`DeviceStore`, `GetFleetMapUseCase`) nhưng chưa lộ qua `TrackingApi`.
6. Hạ tầng: chưa có SES trong `infra/terraform` (chỉ `dns.tf` có Route 53 cho tên miền). Caddy chưa có `/t/*`.
7. Khoá `tracking_link.expire_days` đã liệt kê ở Đ-12 (tab) nhưng chưa có trong `SettingKey`/`R__zz_settings_defaults.sql` (làm như `order.recurring_lead_days` ở P21).

## Lệch so với đặc tả / câu hỏi cho chủ dự án

| # | Chỗ cần chốt | Đề xuất | Ghi vào |
| --- | --- | --- | --- |
| L1 | File phase nói "ảnh giao hàng và ảnh chứng từ"; Đ-47 (ưu tiên hơn) chỉ cho `kind = PHOTO`, không chữ ký, không biên bản | Theo Đ-47 | – |
| L2 | `tracking_links.expires_at` đặt khi đơn kết thúc (`OrderCompleted`/`OrderCancelled`), vậy đường dẫn của đơn đang chạy **chưa hết hạn** | Đúng ý Đ-47; thêm một câu vào Đ-54 | Đ-54 |
| L3 | Đ-47 không nói **ai tạo** đường dẫn cho email "đã giao". Đề xuất: listener tạo lười khi cần gửi, hoặc khi điều phối bấm `POST /tracking-links` | Tạo lười, idempotent theo `order_id` (một đơn một đường dẫn đang hiệu lực) | Đ-54 |
| L4 | "Tin đã lấy hàng" gửi khi `StopTaskCompleted` của điểm `PICKUP` đầu tiên của đơn; đơn nhiều điểm lấy chỉ gửi một lần | Đề xuất; Đ-47 chưa nói | Đ-54 |
| L5 | Trang theo dõi dựng bằng Thymeleaf trong cùng JAR (không React) | Theo Đ-47 ("trang HTML dựng ở máy chủ") | – |
| L6 | Thư bị trả về chưa ghi nhận (ADR-28); `FAILED` chỉ phản ánh lỗi lúc gọi SES | Theo ADR-28 | – |
| L7 | P22-T04 (ZNS) `CHẶN` tới khi khách có OA | Không làm trong lượt này | – |

## Cách chia PR (mỗi PR ≲ 400 dòng, không kể mã sinh)

| PR | Nhánh | Nội dung |
| --- | --- | --- |
| A | `feat/TRK-04-events-projection` | Sự kiện mới/mở rộng, migration 4 bảng + cột `masterdata.customers`, bản chiếu `tracked_orders` |
| B | `feat/TRK-04-tracking-page` | `TrackingApi.latestPosition`, khoá `tracking_link.expire_days`, `/t/{code}`, ảnh, giới hạn tần suất, `/tracking-links`, Caddy |
| C | `feat/PLT-07-email` | `OutboundMessageSender`, `SesEmailSender`, mẫu Thymeleaf, listener gửi, `/outbound-messages`, Terraform SES, việc dọn |
| D | `feat/PLT-07-settings-ui` | `/customers/{id}/notification-settings`, màn cấu hình, nhật ký ở chi tiết đơn, nút sao chép (T03), Playwright (T05) |

PR A trước, B và C sau A (độc lập nhau), D cuối.

## PR A · Sự kiện và bản chiếu (nền của T01, T02)

**Files chính:** `shared/events/dispatch/TripStopPlanChanged.java`, `shared/events/masterdata/CustomerNotificationSettingsChanged.java`, sửa `shared/events/order/{OrderCreated,OrderUpdated}.java`, `shared/events/settlement/PeriodClosed.java`, `V2026121xxxxx__notification_create_tracking_tables.sql`, `V…__masterdata_customer_notification_columns.sql`, `notification/application/TrackedOrderProjector.java`, `notification/infrastructure/TrackedOrderStore.java`.

- [ ] A1. Đọc lại Đ-47 (DDL), `docs/04-api-su-kien.md` § Sự kiện; chốt tên trường sự kiện (`orderPoints [{orderPointId, type, seq, locationName, windowFrom, windowTo}]`, `TripStopPlanChanged{tripId, tripStatus, vehicleId, stops[{stopId, seq, orderIds, finished}]}`).
- [ ] A2. Test đỏ `TrackedOrderProjectorTest` (đơn vị, mock store): `BR…` không có BR mới nên đặt tên `TRK04_projectsOrderCreated`, `TRK04_marksPointDoneOnStopTaskCompleted`, `TRK04_nextStopIsOwnOnlyWhenEarliestUnfinishedStopHasOrder`, `TRK04_noPositionWhenTripNotInProgress`, `TRK04_ignoresReturnOrderPickup`. Chạy: `cd backend && ./mvnw -q test -Dtest=TrackedOrderProjectorTest` → đỏ.
- [ ] A3. Thêm hai sự kiện mới, mở rộng `OrderCreated`/`OrderUpdated` (nạp điểm từ dữ liệu đã có ở nơi phát; cập nhật cả 4+3 chỗ phát) và `PeriodClosed.customerId`; cập nhật test hiện có gọi constructor.
- [ ] A4. Phát `TripStopPlanChanged` ở `dispatch` khi chuyến đổi trạng thái, đổi điểm/thứ tự (kể cả tài xế đổi) hay một điểm kết thúc/bỏ qua; test IT `TripStopPlanChangedIT` (phát đúng một lần mỗi thay đổi).
- [ ] A5. Phát `CustomerNotificationSettingsChanged` ở `masterdata` khi đổi cấu hình (use case ở PR D; PR A chỉ thêm record và cột).
- [ ] A6. Migration: 4 bảng `notification.*` theo Đ-47 (thêm cột chung và `version` cho bảng sửa được), cột `masterdata.customers`; cấp quyền `tms_app` đúng `docs/03-co-so-du-lieu.md:407`.
- [ ] A7. `TrackedOrderProjector` (`@ApplicationModuleListener`, `@SystemOnly`, idempotent theo `eventId`): nghe `OrderCreated`, `OrderUpdated`, `OrderStatusChanged`, `OrderCompleted`, `OrderCancelled`, `StopTaskCompleted`, `TripStopPlanChanged`; ghi `tracked_orders`.
- [ ] A8. Xanh: `./mvnw -q -B spotless:apply && ./mvnw verify -DskipITs`; ArchUnit/Modulith xác nhận không thêm phụ thuộc ngoài bảng. Commit `feat(notification): TRK-04 bản chiếu đơn từ sự kiện`.

## PR B · Trang theo dõi (P22-T01)

**Files chính:** `tracking/TrackingApi.java` (+ `TrackingFacade`), `notification/application/{GetTrackingPageUseCase,CreateTrackingLinkUseCase,RevokeTrackingLinkUseCase,ResolveTrackingPhotoUseCase,TrackingPageRateLimiter}.java`, `notification/web/{TrackingPageController,TrackingLinkController}.java`, `resources/templates/tracking/page.html`, `infra/Caddyfile`, `SettingKey.TRACKING_LINK_EXPIRE_DAYS`.

- [ ] B1. Test đỏ (đơn vị): `TRK04_expiredLinkIs404`, `TRK04_revokedLinkIs404`, `TRK04_unknownCodeIs404SameAsExpired`, `TRK04_hidesOtherOrdersPoints`, `TRK04_hidesPositionWhenNextStopIsNotOwn`, `TRK04_showsPositionWhenNextStopIsOwnAndTripInProgress`, `TRK04_photosOnlyKindPhoto`, `TRK04_rateLimitedAfter30PerMinute` (429).
- [ ] B2. `TrackingApi.latestPosition(companyId, vehicleId)` → `Optional<VehiclePositionView>` (toạ độ làm tròn theo phạm vi cần; không trả biển số, tốc độ). Test `TrackingApiTest`.
- [ ] B3. Khoá `tracking_link.expire_days` (1…90, mặc định 7) vào `SettingKey`, `R__zz_settings_defaults.sql`, tăng số khoá trong `SettingsCacheIT`/chú thích (như P21), test khoảng trong `SettingValidatorTest`.
- [ ] B4. Mã đường dẫn ≥ 128 bit (`SecureRandom`, base64url), `expires_at` đặt khi nhận `OrderCompleted`/`OrderCancelled` (L2).
- [ ] B5. Use case `/t/{code}` (`@PublicEndpoint`), `Thymeleaf` mẫu tiếng Việt, escape mặc định (không `th:utext`), `Cache-Control: no-store`, `X-Robots-Tag: noindex`, `Referrer-Policy: no-referrer`.
- [ ] B6. `/t/{code}/photos/{n}` → 302 tới URL S3 ký sẵn 5 phút (cùng chuẩn `/p/`).
- [ ] B7. `/api/v1/tracking-links` (GET lấy, POST tạo lười) và `POST /{id}/revoke`; `@UseCaseEndpoint`, `x-permission`; thêm vào `EndpointPermissionIT` (5 vai trò); `AuditRecord` khi thu hồi.
- [ ] B8. Caddyfile thêm `handle /t/* { reverse_proxy app:8080 }` và bỏ mã khỏi log như `/p/` (kiểm `infra/tests`).
- [ ] B9. IT trên PostGIS: `TrackingPageIT` dựng bản chiếu rồi gọi qua `MockMvc`; tab 7 ghi rõ dữ liệu hiện công khai, tab 4/1 bỏ "chưa hiện thực".
- [ ] B10. Xanh, `spec-reviewer`, `tms-done-check`, commit `feat(notification): TRK-04 trang theo dõi đơn /t/{code}`.

## PR C · Gửi email (P22-T02)

**Files chính:** `notification/application/{OutboundMessageSender,CustomerMessageListener,OutboundMessageStore…}.java`, `notification/infrastructure/{SesEmailSender,InMemoryOutboundSender}.java`, `resources/templates/mail/*.html`, `infra/terraform/modules/tms-env/ses.tf` (+ `dns.tf` bản ghi DKIM/SPF/DMARC), `infra/tests/*.tftest.hcl`.

- [ ] C1. Test đỏ: `PLT07_sendsOncePerEventRecipientChannel` (gửi lại cùng `event_id` không gửi hai lần: đặt cả ở đơn vị lẫn IT với `unique (event_id, recipient, channel)`), `PLT07_disabledCustomerGetsNothing`, `PLT07_eventNotSelectedGetsNothing`, `PLT07_returnOrderPickupNotSent` (Đ-47), `PLT07_failureRecordedFailedWithoutFullEmail`, `PLT07_deliveredMailCarriesTrackingLink`.
- [ ] C2. `OutboundMessageSender` + bản giả lập ghi vào bộ nhớ (dùng ở profile test/local).
- [ ] C3. `CustomerMessageListener` (`@ApplicationModuleListener`, `@SystemOnly`) nghe `StopTaskCompleted`, `OrderCompleted`, `PeriodClosed`: tra cấu hình bản sao `customer_notification_settings` (cập nhật từ `CustomerNotificationSettingsChanged`), chèn `outbound_messages` `PENDING` rồi gửi; cập nhật `SENT`/`FAILED`+`error_code`.
- [ ] C4. `SesEmailSender` (AWS SDK v2 `sesv2`; thêm dependency và ghi lý do trong PR: SDK đã dùng cho S3, cùng nhóm phiên bản), địa chỉ gửi và vùng từ biến môi trường; không log email đầy đủ (che `a***@domain`).
- [ ] C5. Mẫu email Thymeleaf (4 loại tin) và test hiển thị.
- [ ] C6. `GET /api/v1/outbound-messages?orderId=` (`order.read`), `EndpointPermissionIT`.
- [ ] C7. Terraform: SES identity cho tên miền, DKIM, SPF, DMARC trên Route 53, quyền `ses:SendEmail` cho vai trò EC2 giới hạn theo identity; `bash infra/tests/terraform-check.sh` (mock provider) xanh. Không `terraform apply`.
- [ ] C8. Việc dọn 03:00 (ShedLock): xoá tin quá 12 tháng, đường dẫn hết hạn > 90 ngày và bản chiếu đi kèm (Đ-47); test `RetentionJobTest`/IT.
- [ ] C9. Xanh, review, commit `feat(notification): PLT-07 gửi email qua SES`. Ghi vào PR: chủ dự án xin SES ra khỏi sandbox, và việc pháp chế rà (tab 7).

## PR D · Cấu hình, sao chép, Playwright (P22-T03, T05)

- [ ] D1. `GET/PUT /api/v1/customers/{id}/notification-settings` (`masterdata.read`/`write`, `AuditRecord`, 409 `VERSION_CONFLICT`), use case ở `masterdata`, phát `CustomerNotificationSettingsChanged`; kiểm email hợp lệ, tối đa N địa chỉ (đề xuất 5).
- [ ] D2. Màn hình khách hàng: bật kênh, chọn sự việc, danh sách email (chuỗi ở `vi.ts`).
- [ ] D3. Chi tiết đơn: lịch sử thông báo + nút "Sao chép đường dẫn" (câu ngắn kèm đường dẫn, gọi `POST /tracking-links` nếu chưa có) ở chi tiết đơn **và** bảng điều phối (T03).
- [ ] D4. Playwright `frontend/e2e/tracking-notify.spec.ts`: bật thông báo cho khách, hoàn thành một điểm qua REST (đã có helper `support/api.ts`), thấy dòng "đã gửi" ở chi tiết đơn, mở `/t/{code}` thấy ảnh. Hộp thư giả = `InMemoryOutboundSender` đọc qua `/outbound-messages`; **không** thêm endpoint chỉ-e2e.
- [ ] D5. Xanh `pnpm verify`; cập nhật `docs/plan/README.md` (P22 `ĐANG LÀM`/phần còn chặn), tab 0/1/4/6/7, Đ-54.

## Điểm chặn còn lại sau PR A…D

- P22-T04 (Zalo ZNS): chờ khách có OA đã xác thực; chưa làm.
- Email thật từ `staging`: cần P03 (AWS), tên miền, SES ra khỏi sandbox (chủ dự án xin).
- Rà pháp chế dữ liệu hiện công khai và dữ liệu ra nước ngoài (tab 7).
