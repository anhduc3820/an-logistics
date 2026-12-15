# P23 · Ứng dụng tài xế trên Google Play và App Store: plan chi tiết

> Lập 2026-12-15, **chưa duyệt**. Phase này đứng sau phát hành (ADR-27) và cần P03 (tên miền `prod` có HTTPS), P20-T03 (Web Push thật) và khách xác nhận (P18-T01, hiện chỉ là quyết định tạm). Plan này tách phần làm được ngay trên máy phát triển khỏi phần chờ bên ngoài, để khi các điều kiện đủ thì bắt đầu ngay.

**Goal:** tài xế cài ứng dụng từ Google Play (Android, TWA) và App Store (iOS, Capacitor), đăng nhập một lần, nhận thông báo chuyến mới; vẫn một mã nguồn `apps/driver`, một bộ đồng bộ Dexie, một bộ sự kiện chỉ ghi thêm (ADR-05, ADR-06, ADR-27).

**Architecture:** vỏ native chỉ nạp và bọc PWA hiện có. Máy chủ chỉ đổi ở một chỗ: kênh thông báo APNs cho iOS. Lớp `platform` mới trong `apps/driver` chọn đường camera và thông báo theo môi trường; mã nghiệp vụ không nhân đôi.

**Tech Stack:** Bubblewrap (Android TWA), Capacitor 7+ và các plugin Camera, Push Notifications (iOS), APNs token-based (khoá `.p8`), Vitest, GitHub Actions (runner macOS cho iOS), Caddy.

**Global Constraints:** tài khoản Google Play và Apple Developer do công ty đứng tên, chủ dự án tạo, agent không tạo và không giữ khoá ký hay khoá `.p8` (CLAUDE.md, P23-T04). Không thêm hạ tầng hay thư viện mà chưa có ADR hoặc lý do ghi trong PR. Camera chỉ chụp trực tiếp, không chọn ảnh có sẵn (DRV-05).

## Căn cứ

| Việc | Nguồn |
| --- | --- |
| Quyết định PWA trước, vỏ native sau; Android TWA trước, iOS Capacitor có camera và APNs | `docs/adr/ADR-27-phat-hanh-pwa-truoc-kho-ung-dung-sau.md` (Quyết định, Hệ quả); `docs/plan/P23-ung-dung-tai-xe-tren-kho-ung-dung.md:7-47` |
| Một mã nguồn, offline-first, sự kiện chỉ ghi thêm | ADR-05, ADR-06 (`docs/11-adr.md:23-24`) |
| Thông báo đẩy: nội dung chỉ `{type, tripId, title}`, mỗi thiết bị một đăng ký, 404/410 thì xoá, iPhone phải cài vào màn hình chính | `docs/05-ung-dung-tai-xe.md:141-146` |
| Cài đặt, lưu trữ, `driver.min_app_version`, 426 | `docs/05-ung-dung-tai-xe.md:160-168`; `docs/04-api-su-kien.md:31` |
| Bài thử trên thiết bị | `docs/05-ung-dung-tai-xe.md:179-193` |
| Bảng đăng ký đẩy hiện có | `docs/dinh-chinh-dac-ta.md:155-162`; `backend/src/main/resources/db/migration/V202612080910__identity_create_push_subscriptions.sql` |
| API `/driver/push-subscriptions`, `/driver/bootstrap` | `docs/04-api-su-kien.md:157,164` |
| Cổng gửi thông báo `PushSender`, bản `WebPushSender`/`InMemoryPushSender`/`NoPushSender` | `backend/.../notification/application/PushSender.java`; `.../notification/infrastructure/` |
| Phiên tài xế 30 ngày, cookie `SESSION` `SameSite=Lax` | `docs/07-bao-mat.md:12` |
| Caddy phục vụ `/driver/*`; thêm `/.well-known/*` | `infra/Caddyfile:92`; `docs/08-ha-tang-van-hanh.md` § Caddy |
| Ứng dụng tài xế hiện có: `pwa/pushRegistration.ts`, `pwa/installDetection.ts`, `media/photoCapture.ts`, `media/PhotoField.tsx` | `frontend/apps/driver/src/` |

## Việc làm được ngay và việc chờ

| Phần | Làm được trên máy này | Chờ |
| --- | --- | --- |
| T03 máy chủ APNs (migration, `ApnsPushSender`, API nhận loại kênh, bản giả cho kiểm thử) | Có | Khoá `.p8` thật và `Team ID` (chủ dự án) để thử với APNs thật |
| Lớp `platform` ở `apps/driver` (chọn camera, đăng ký đẩy theo môi trường) cùng Vitest | Có | – |
| T01 dự án TWA (`twa-manifest.json`), Caddy `assetlinks.json`, job CI build `.aab` | Viết được tệp cấu hình; **không** build được (không có Android SDK/JDK Bubblewrap ở đây) | Dấu vân tay khoá ký, tên miền `prod` (P03), tài khoản Play Console |
| T02 dự án Capacitor iOS | Viết được cấu hình và mã web; **không** build (cần macOS và Xcode) | Máy macOS hoặc runner, tài khoản Apple Developer, iPhone thử |
| T04 chính sách quyền riêng tư, runbook | Có | Pháp lý duyệt nội dung, tài khoản hai kho |

## Quyết định cần chủ dự án chốt trước khi làm T02 (không đoán)

1. **iOS nạp ứng dụng thế nào:** (a) `server.url` trỏ tới `https://<tên miền>/driver/` (cookie `SESSION` cùng nguồn nên hoạt động, cập nhật web không cần phát hành lại, nhưng mở lần đầu khi mất sóng sẽ trống và Apple có thể từ chối theo guideline 4.2 "vỏ bọc web"); (b) đóng gói sẵn bản build (nạp được khi mất sóng, nhưng API khác nguồn nên cookie `SameSite=Lax` không gửi, cần đổi cách xác thực, và là lệch so với đặc tả phiên). **Đề xuất: (a), kèm thông báo APNs và camera native để có đủ tính năng native khi nộp duyệt.** Ghi thành ADR mới (không sửa ADR-27).
2. **Service worker trong WKWebView:** Workbox chỉ chạy trong WKWebView khi tên miền nằm trong `WKAppBoundDomains` (`limitsNavigationsToAppBoundDomains`). Cần một bước thử (spike) trên iPhone thật để biết ngoại tuyến có chạy trong vỏ iOS hay không; nếu không, ngoại tuyến iOS dựa vào bản cài vào màn hình chính. Chưa có số liệu, không giả định.
3. **Ai trả phí:** Apple 99 USD/năm, Google 25 USD một lần (khảo sát câu 67: công ty tự trả); xác nhận lại lúc làm vì phí có thể đổi (ADR-27, Hệ quả).

## PR A · T03 máy chủ gửi thông báo qua APNs (`feat/PLT-03-apns-sender`)

Không phụ thuộc vỏ native; làm trước, kiểm thử bằng APNs giả.

- [ ] A1. Đọc lại `PushSubscriptionStore`, `RegisterPushSubscriptionUseCase`, `WebPushSender` và nơi chọn bản gửi (`tms.push.sender`), rồi chốt chữ ký thật; plan này chỉ nêu tên đã thấy trong mã.
- [ ] A2. Migration mới `V…__identity_push_subscriptions_add_channel.sql`: cột `channel text not null default 'WEB_PUSH' check (channel in ('WEB_PUSH','APNS'))`, cột `apns_token text`, ràng buộc: `WEB_PUSH` thì `endpoint, p256dh, auth` có giá trị, `APNS` thì `apns_token` có giá trị. `endpoint` hiện `not null unique`: đổi bằng migration hai bước (không sửa migration cũ). Cập nhật tab 3 và DDL ở `docs/dinh-chinh-dac-ta.md:155`.
- [ ] A3. Kiểm thử đỏ `BR`-mã `PLT03_`: một tài xế có cả hai loại đăng ký nhận đúng một lần mỗi kênh; APNs trả `410 Unregistered` thì xoá đăng ký; nội dung chỉ `{type, tripId, title}`.
- [ ] A4. `ApnsPushSender` sau `PushSender`: JWT ES256 (khoá `.p8`, `Key ID`, `Team ID` lấy từ SSM qua `render-env.sh`), HTTP/2 tới APNs, `apns-topic` là bundle id. Chọn thư viện hoặc dùng `java.net.http` (HTTP/2 có sẵn): **chốt theo tình trạng bảo trì lúc làm và ghi lý do trong PR**, như P20-T03.
- [ ] A5. API `POST /driver/push-subscriptions` nhận thêm `channel` và `apnsToken` (thay đổi chỉ cộng thêm, oasdiff); cập nhật tab 4 và `x-permission` giữ `driver.self`.
- [ ] A6. Cấu hình `tms.push.apns.*` (không cho bản giả ở prod: thêm vào `FakeAdapterGuard`), tab 6, tab 8; IAM/SSM cho ba tham số mới.
- [ ] A7. IT với máy chủ APNs giả (WireMock HTTP/2 hoặc bản giả trong `*IT`), `EndpointPermissionIT` cho thân mới; `./mvnw verify`.

## PR B · Lớp `platform` ở ứng dụng tài xế (`feat/DRV-01-platform-layer`)

- [ ] B1. Vitest đỏ cho `platform/detectPlatform.ts`: trả `web`, `android-twa` (nhận qua `document.referrer` bắt đầu bằng `android-app://`), `ios-native` (qua `window.Capacitor?.isNativePlatform()`).
- [ ] B2. `platform/camera.ts`: giao diện `capturePhoto()`; bản `web` giữ `openRearCamera`/`PhotoField` hiện có, bản `ios-native` dùng plugin Camera với **nguồn `CAMERA` duy nhất** (cấm chọn thư viện ảnh, DRV-05). Cả hai trả `Blob` rồi đi tiếp qua `encodeStampedJpeg` và `buildLocalBlob` như cũ.
- [ ] B3. `platform/push.ts`: `web` dùng `subscribeToPush` hiện có; `ios-native` dùng plugin Push Notifications, gửi `channel: 'APNS'` và `apnsToken` tới `/driver/push-subscriptions`. Bấm thông báo mở đúng chuyến (`{type, tripId}`).
- [ ] B4. Plugin chỉ được `import` động trong nhánh `ios-native` để bản web và TWA không kéo mã Capacitor. Kiểm tra kích thước bản build không tăng.
- [ ] B5. `pnpm verify`; luồng Playwright 3, 4, 6 vẫn xanh với bản web (tiêu chí ra phase).

## PR C · T01 Android: Trusted Web Activity (`feat/DRV-01-android-twa`)

- [ ] C1. `mobile/android/` (thư mục mới, ghi vào `README.md`): `twa-manifest.json` Bubblewrap trỏ `https://<tên miền>/driver/`, `packageId` do chủ dự án chốt, `minSdk`, biểu tượng lấy từ manifest PWA. **Không** commit khoá ký, `keystore` hay mật khẩu; `.gitignore` chặn.
- [ ] C2. Caddy: `handle /.well-known/assetlinks.json` trả tệp tĩnh chứa dấu vân tay SHA-256 của khoá ký (giá trị do chủ dự án đưa); `infra/tests/caddy.test.sh` thêm kiểm tra tệp trả `200`, `application/json`, không qua `/driver/*`. Tab 8 ghi thêm.
- [ ] C3. Job CI `android-release` chạy khi có tag `driver-android-v*`: JDK + Bubblewrap build `.aab`, ký bằng bí mật CI, tải lên kênh thử nội bộ Google Play. Chưa kích hoạt đến khi chủ dự án nạp bí mật (không có bí mật thì job thoát có thông báo rõ, không đỏ nhầm).
- [ ] C4. Thông báo dùng Web Push sẵn có (Chrome trong TWA hỗ trợ), không đổi máy chủ; ghi lại trong tab 5.
- [ ] C5. Thử tay (chủ dự án hoặc tài xế, trên máy Samsung của tài xế): camera, mất sóng, thông báo, cập nhật bản web không cần phát hành lại app. Chưa chạy được ở đây.

## PR D · T02 iOS: vỏ Capacitor (`feat/DRV-01-ios-shell`)

Chỉ bắt đầu sau khi chốt ba quyết định ở trên và có máy macOS.

- [ ] D1. `mobile/ios/` dự án Capacitor, `capacitor.config.ts` với `server.url` (nếu chốt (a)), `ios.limitsNavigationsToAppBoundDomains` và `WKAppBoundDomains` theo kết quả spike.
- [ ] D2. Quyền: `NSCameraUsageDescription` (tiếng Việt, nêu rõ chỉ chụp ảnh giao nhận), `NSLocationWhenInUseUsageDescription`; **không** xin vị trí nền nếu chưa có đồng ý PLT-06 và quyết định riêng.
- [ ] D3. Khả năng đẩy: `aps-environment`; bundle id khớp `apns-topic` của A4.
- [ ] D4. Mở bản đồ dẫn đường bằng `maps://`/Google Maps (không nhúng bản đồ trả phí).
- [ ] D5. Job CI macOS `ios-release` (tag `driver-ios-v*`): build, ký, đưa lên TestFlight. Phí runner macOS tính theo phút: ghi vào kế hoạch chi phí tab 8 trước khi bật.
- [ ] D6. Thử tay trên iPhone: 20 ảnh liên tiếp, máy bay 30 phút, thông báo màn hình khoá; xác nhận IndexedDB không bị iOS xoá (khác Safari thường). Chưa chạy được ở đây.

## PR E · T04 phát hành lên kho (`docs/DRV-01-store-release`)

- [ ] E1. Trang chính sách quyền riêng tư công khai (`/chinh-sach-quyen-rieng-tu`, tĩnh qua Caddy) dựa trên tab 7 và màn đồng ý PLT-06; mô tả quyền vị trí và camera bằng tiếng Việt. **Cần pháp lý đọc trước khi công bố** (cùng điểm rà soát đã nêu ở P22).
- [ ] E2. Runbook `docs/runbooks/phat-hanh-app-tai-xe.md`: tăng phiên bản, build, kênh thử nội bộ và TestFlight, nộp duyệt, xử lý bị từ chối, khớp `driver.min_app_version` (tab 5:168).
- [ ] E3. Cập nhật tab 5 (cài từ kho), `docs/huong-dan/tai-xe.md`, tab 8 (bí mật mới, hai job CI mới), `docs/plan/README.md` (P23).
- [ ] E4. Tài khoản Google Play Console và Apple Developer: chủ dự án tạo; agent không tạo.

## Tiêu chí ra phase (từ file phase, giữ nguyên)

- [ ] 7 tài xế cài được từ kho (kênh thử nội bộ là đủ), đăng nhập một lần, nhận thông báo chuyến mới.
- [ ] Luồng 3, 4, 6 (Playwright) vẫn xanh với bản web; danh sách thử tay trên hai nền tảng đạt.
- [ ] Không có mã nghiệp vụ nào bị nhân đôi giữa web và native.

## Điểm chặn

- P03: không có tên miền `prod` có HTTPS thì không có `assetlinks.json` hợp lệ và không thử được vỏ nào.
- ADR-27 là quyết định tạm, khách chưa xác nhận bằng văn bản; nếu khách đòi ứng dụng trên kho ngay bản đầu thì thứ tự đổi.
- P20-T03 (Web Push thật) cho TWA; APNs thật cần khoá `.p8` của chủ dự án.
- Apple duyệt mất vài ngày, có thể bị từ chối lần đầu (guideline 4.2): tính vào tiến độ.

## Lệch so với đặc tả

Chưa có. Hai điểm sẽ cần Đ-xx hoặc ADR mới nếu làm: cách iOS nạp ứng dụng (ADR mới, bổ sung ADR-27) và cột `channel` trên `identity.push_subscriptions` (Đ-xx, sửa tab 3 và tab 4).
