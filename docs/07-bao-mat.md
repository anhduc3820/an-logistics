# 7. Bảo mật & dữ liệu cá nhân

Mục tiêu là đạt mức 2 của OWASP ASVS cho một ứng dụng nội bộ có dữ liệu vị trí cá nhân. Ba nguyên tắc: quyền luôn kiểm tra ở máy chủ, dữ liệu cá nhân thu ít nhất có thể, và mọi truy cập nhạy cảm đều để lại dấu vết.

## Đăng nhập và phiên

| Hạng mục | Quy định |
| --- | --- |
| Tài khoản | Do Quản trị cấp; đăng nhập bằng số điện thoại (chuẩn hoá về `+84…`, duy nhất toàn hệ thống) và mật khẩu. Không có tự đăng ký |
| Mật khẩu | Băm bằng Argon2id (`Argon2PasswordEncoder` của Spring Security). Tối thiểu 8 ký tự, không nằm trong danh sách mật khẩu phổ biến. Mật khẩu do quản trị đặt phải đổi ở lần đăng nhập đầu. Mật khẩu mới phải khác mật khẩu hiện tại; đổi xong thì mọi phiên khác của người đó bị thu hồi (Đ-67) |
| Buộc đổi mật khẩu | Khi `users.must_change_password` còn bật, máy chủ trả `403 PASSWORD_CHANGE_REQUIRED` cho mọi đường `/api/v1/**`, trừ `GET /me`, `POST /me/password`, `POST /auth/login`, `POST /auth/logout`, `POST /driver/events:batch`, `POST /driver/events/undeliverable` và `POST /driver/uploads`. Ba đường của tài xế để không mất việc và SOS đã ghi trên máy. Cờ đọc từ PostgreSQL ở mỗi yêu cầu, không qua Redis (Đ-67) |
| Chống dò mật khẩu | Sai 5 lần trong 15 phút từ một địa chỉ IP thì chỉ chặn tài khoản đó ở địa chỉ đó; sai 50 lần trong 15 phút từ mọi địa chỉ thì khoá cả tài khoản 15 phút (`users.locked_until`), ghi nhật ký `ACCOUNT_LOCKED` và báo người có quyền `user.manage` (Đ-72); giới hạn 20 lần đăng nhập mỗi phút cho mỗi địa chỉ IP (Bucket4j, bộ đếm lưu trong PostgreSQL, Đ-13); trả cùng một thông báo cho mọi trường hợp sai, và luôn tính băm đúng một lần để thời gian trả lời không cho biết số nào có tài khoản (Đ-67). Các ngưỡng này là cấu hình môi trường, không nằm trong bảng cài đặt |
| Phiên | Spring Session JDBC; cookie `SESSION` với `HttpOnly; Secure; SameSite=Lax; Path=/`. Đổi mã phiên sau khi đăng nhập. Web: hết hạn sau 8 giờ không hoạt động. Tài xế: 30 ngày, gia hạn khi dùng |
| Gắn thiết bị | Mỗi phiên lưu `deviceId` (sinh khi cài ứng dụng), tên thiết bị, IP, lần dùng cuối ở bảng `identity.user_sessions`, khoá theo SHA-256 của mã phiên; API và nhật ký cũng chỉ mang giá trị băm (Đ-13, Đ-72). `shared.spring_session` vẫn giữ mã phiên thật, nên bản sao lưu phải được mã hoá. Quản trị xem và thu hồi từng phiên hoặc tất cả (đăng xuất từ xa khi mất máy) |
| CSRF | `CookieCsrfTokenRepository`: cookie `XSRF-TOKEN` đọc được bằng JavaScript, giao diện gửi lại qua header `X-XSRF-TOKEN` cho mọi yêu cầu ghi |
| Không dùng | JWT lưu ở trình duyệt, localStorage cho thông tin đăng nhập. Ứng dụng Android/iOS sau này sẽ dùng token riêng, cấp qua endpoint riêng |

## Quyền

Vai trò là tập quyền lưu trong cơ sở dữ liệu. Mã chỉ kiểm tra **quyền**, không bao giờ kiểm tra tên vai trò. Quyền chức năng do **jCasbin** quyết định (ADR-18, Đ-20), mô hình RBAC có miền là `company_id`:

- **Nơi lưu:** bảng `identity.casbin_rule` là nguồn dữ liệu duy nhất (`p` = vai trò có quyền gì, `g` = người giữ vai trò nào), ghi bằng `JdbcClient` (adapter tự viết, ADR-25) trong cùng giao dịch với nhật ký thao tác. Chỉ use case của `identity` (quyền `user.manage`) được ghi (ADR-21, Đ-23). Mỗi lần đổi ghi nhật ký `AUTHZ_POLICY_CHANGED` với `entity_type` là `Role` (tập quyền) hoặc `User` (vai trò được gán); vai trò hoặc người dùng ngoài công ty, hay vai trò đã lưu trữ, trả 404; `version` lệch trả 409 (Đ-32). Chặn mọi thao tác (khoá tài khoản, gỡ vai trò, bỏ quyền `user.manage`, lưu trữ vai trò) khiến công ty không còn tài khoản `ACTIVE` nào giữ quyền `user.manage`: trả `422 LAST_USER_MANAGER` (Đ-34).
- **Đồng bộ giữa các máy chủ:** sau commit, máy hiện tại nạp lại chính sách và phát tin qua watcher Redis; mọi máy còn so `identity.authz_policy_version` mỗi 60 giây để bù khi mất tin. Đổi quyền có hiệu lực ngay ở lần gọi kế tiếp, không cần đăng nhập lại.
- **Điểm kiểm tra:** ở tầng use case, không ở controller, để việc gọi từ nơi khác cũng được kiểm tra. Mỗi use case có đúng một đánh dấu (Đ-25), ArchUnit kiểm:
  - `@RequiresPermission(Permission.X)` hoặc `anyOf = {…}`: Casbin quyết định;
  - `@AuthenticatedOnly`: mọi người đã đăng nhập (`/me`, đổi mật khẩu, thông báo của mình, đọc tham số);
  - `@PublicEndpoint`: không cần đăng nhập, bắt buộc có giới hạn số lần gọi (`/auth/login`, `/p/{code}`, `/t/{code}`);
  - `@SystemOnly`: chỉ việc nền và nơi nhận sự kiện. `SYSTEM` không phải vai trò trong Casbin.
- Spring Security chỉ lo xác thực (phiên, cookie, CSRF, khoá đăng nhập).

Bảng dưới là gán mặc định, chuyển từ ma trận phân quyền trong kế hoạch (mục 5.2). Đã đối chiếu với ma trận 5.2 và cột "Quyền" ở tab 4: ba nguồn khớp nhau (Đ-11). Dữ liệu khởi tạo ghi bằng migration `R__`, theo kiểu chỉ thêm khi chưa có.

| Quyền | Ý nghĩa | Quản trị | Điều phối | Kế toán | BGĐ | Tài xế |
| --- | --- | --- | --- | --- | --- | --- |
| `user.manage` | Tài khoản, vai trò, phiên | ✔ | | | | |
| `settings.manage` | Tham số, danh mục lý do | ✔ | | | | |
| `masterdata.read` | Xem danh mục | ✔ | ✔ | ✔ | ✔ | |
| `masterdata.write` | Khách hàng, bên gửi/nhận, địa điểm | ✔ | ✔ | | | |
| `contract.write` | Hợp đồng, quy tắc kỳ | ✔ | | ✔ | | |
| `carrier.write` | Nhà xe thuê ngoài | ✔ | ✔ | | | |
| `fleet.read` | Xem xe, tài xế, giấy tờ | ✔ | ✔ | ✔ | ✔ | |
| `fleet.write` | Sửa hồ sơ xe, tài xế, giấy tờ, gắn thiết bị, loại giấy tờ | ✔ | | | | |
| `fleet.status` | Đổi trạng thái sẵn sàng, ngày nghỉ tài xế | ✔ | ✔ | | | |
| `order.read` | Xem đơn | ✔ | ✔ | ✔ | ✔ | |
| `order.write` | Tạo, sửa, tách, huỷ đơn | hỗ trợ | ✔ | | | |
| `trip.read` | Xem chuyến, màn hình điều phối, việc cần xử lý | ✔ | ✔ | ✔ | ✔ | |
| `trip.dispatch` | Lập, gán, gửi, thu hồi, huỷ, chuyển chuyến | hỗ trợ | ✔ | | | |
| `trip.backfill` | Nhập bù | | ✔ | | | |
| `trip.edit_completed` | Sửa số liệu sau hoàn thành | | ✔ | | | |
| `edit.approve` | Xác nhận lần sửa vượt ngưỡng (không tự duyệt, Đ-15) | | | ✔ | | |
| `workitem.handle` | Nhận, xử lý, đóng việc cần xử lý; nhận SOS | | ✔ | | | |
| `map.view` | Bản đồ đội xe trực tiếp | ✔ | ✔ | ✔ | ✔ | |
| `paperwork.read` | Xem chứng từ gốc | ✔ | ✔ | ✔ | ✔ | |
| `paperwork.office` | Xác nhận đã nhận, đã trả khách | | | ✔ | | |
| `statement.read` | Xem bảng kê | ✔ | ✔ | ✔ | ✔ | |
| `statement.export` | Xuất bảng kê | | | ✔ | ✔ | |
| `statement.manage` | Ghi nhận khách xác nhận; bỏ qua sai lệch của kỳ đã chốt (Đ-68) | | | ✔ | | |
| `period.close` | Chốt kỳ | | | ✔ | | |
| `period.reopen.request` | Đề nghị mở lại kỳ | | | ✔ | | |
| `period.reopen.approve` | Duyệt mở lại kỳ | | | | ✔ | |
| `report.read` | Xem báo cáo | ✔ | ✔ | ✔ | ✔ | |
| `report.export` | Xuất báo cáo | | | | ✔ | |
| `audit.read` | Xem toàn bộ nhật ký | ✔ | | | ✔ | |
| `audit.read.settlement` | Xem nhật ký phần đối soát | | | ✔ | | |
| `sos.escalation` | Nhận SOS khi bị leo thang (Đ-19) | | | | ✔ | |
| `driver.self` | Dùng API tài xế với dữ liệu của mình | | | | | ✔ |

Mã vai trò: `ADMIN` (Quản trị), `DISPATCHER` (Điều phối), `ACCOUNTANT` (Kế toán), `DIRECTOR` (Ban giám đốc), `DRIVER` (Tài xế), đều có `is_system = true`: quản trị sửa được tập quyền nhưng không lưu trữ được vai trò. Bản gốc gộp `report.read` / `report.export` thành một dòng; ở đây tách thành hai quyền riêng (Đ-11).

- **"hỗ trợ":** Quản trị có quyền này để xử lý dữ liệu khi cần. Về mặt mã đây là quyền bình thường; mọi thao tác ghi nhật ký với `actor_roles` chứa `ADMIN`.
- **Phạm vi `audit.read.settlement`:** các dòng `audit_log` có `entity_type` thuộc `SettlementPeriod`, `StatementLine`, `StatementVersion`, `PeriodReopenRequest`, `Correction`, `Paperwork` (Đ-11).
- **Kiểm tra theo dữ liệu** (không dùng Casbin, mà là điều kiện SQL qua `AccessScope`): tài xế chỉ thấy chuyến của mình (BR-19, trả 404); khi bật giới hạn chi nhánh, điều phối chỉ thấy đơn và chuyến có `branch_id` thuộc chi nhánh được gán.

Quyền được hỏi hai lần bằng cùng một cách quyết định: ở cửa web trước khi đọc dữ liệu gửi lên, để người thiếu quyền không dò được cấu trúc yêu cầu qua lỗi 400/422, và ở use case, nơi quyết định cuối (Đ-76).

Mọi endpoint phải có bài kiểm thử tự động chứng minh: đúng quyền thì được, thiếu quyền thì 403 kể cả khi thân yêu cầu sai, tài xế khác thì 404. Ngoài ra có kiểm thử chính sách Casbin cho toàn bộ ma trận 5 vai trò × 32 quyền, và bốn ca kiểm thử nhiều máy chủ ở ADR-21.

## Dữ liệu cá nhân

Hệ thống xử lý dữ liệu cá nhân của tài xế, nhân viên và người liên hệ của khách. Kế hoạch xếp vị trí của tài xế vào dữ liệu nhạy cảm theo Luật Bảo vệ dữ liệu cá nhân 2025 (hiệu lực 01/01/2026) và Nghị định 356/2025. Phần mềm cung cấp các cơ chế dưới đây; hồ sơ và nghĩa vụ của doanh nghiệp do khách hàng rà soát với tư vấn pháp lý.

| Dữ liệu | Mục đích | Ai được xem | Thời hạn |
| --- | --- | --- | --- |
| Họ tên, số điện thoại người dùng | Đăng nhập, liên lạc | Người có `fleet.read` hoặc `user.manage`. Chỉ lưu ở `identity.users`; `fleet` đọc qua `IdentityApi` (Đ-14) | Khi còn làm việc + theo quy định lưu trữ |
| GPLX (hạng, số, hạn, ảnh) | Kiểm tra điều kiện lái xe | `fleet.read` | Như trên |
| Vị trí điện thoại của tài xế | Xác nhận thao tác tại điểm, bản đồ khi thiếu dữ liệu thiết bị | `map.view`; chi tiết theo chuyến: `trip.read` | 12 tháng |
| Vị trí xe từ thiết bị | Điều phối, đối soát quãng đường | Như trên | 12 tháng |
| Ảnh giao hàng, chữ ký, tên người nhận | Bằng chứng giao hàng | `trip.read`, `statement.read`; khách của công ty xem ảnh qua đường dẫn `/p/{code}` có hạn | 24 tháng hoặc theo hợp đồng |
| Toạ độ điện thoại tại từng thao tác (đến, rời điểm, chụp ảnh, ký nhận) | Bằng chứng giao hàng, kiểm vùng địa lý (BR-10) | `trip.read` | 24 tháng, cùng hạn với ảnh (Đ-29). Lưu ở `execution.event_locations`, tách khỏi `driver_events` để xoá được |
| Nội dung thao tác điện thoại không gửi được (có thể có tên người nhận) | Văn phòng nhập thay hoặc bỏ qua | `trip.backfill` | Như `driver_events`. Không chứa toạ độ; lưu ở `execution.undelivered_events` (Đ-62) |
| Người liên hệ của khách | Liên lạc khi giao nhận | `masterdata.read`; tài xế trong chuyến | Khi còn quan hệ khách hàng |
| Nội dung và người nhận thông báo gửi khách (Đ-47) | Báo tình trạng đơn | `order.read` | 12 tháng |

Dữ liệu cá nhân **không** được đưa vào cache Redis (ADR-20). Mã thiết bị APNs và địa chỉ Web Push (`identity.push_subscriptions`) cũng không vào log hay cache (Đ-55).

**Gửi ra bên thứ ba và trang công khai (ADR-28, Đ-47):** email người liên hệ của khách qua Amazon SES; số điện thoại qua Zalo (khi bật). Trang `/t/{code}` hiện trạng thái, giờ, ảnh giao hàng và vị trí xe khi đang tới điểm của đơn; không hiện tên, số điện thoại tài xế, chữ ký, tên người nhận, dữ liệu của đơn khác. Khách hàng của công ty cần được pháp chế rà việc này và việc đặt dữ liệu ở nước ngoài trước khi phát hành.

Cơ chế bắt buộc:

- **Đồng ý:** chính sách xử lý dữ liệu vị trí có số phiên bản; tài xế phải đọc và đồng ý trước khi dùng. Lưu `consents (user_id, policy_version, granted_at, withdrawn_at, device_id, ip)`. Chính sách đổi phiên bản thì hỏi lại. `identity` phát `ConsentGranted`/`ConsentWithdrawn` để `execution` và `tracking` tự bỏ toạ độ khi không có đồng ý (Đ-24).
- **Rút đồng ý:** một nút trong ứng dụng; có hiệu lực ngay (BR-28). Dữ liệu đã thu hợp lệ trước đó vẫn giữ theo thời hạn.
- **Chỉ thu trong ca:** không thu vị trí điện thoại ngoài ca; ca tự đóng khi không hoạt động (BR-27).
- **Nhật ký truy cập:** mở lịch sử vị trí của một chuyến, xuất dữ liệu có toạ độ, xem hồ sơ tài xế đều ghi `audit_log` với hành động `PERSONAL_DATA_VIEWED` / `PERSONAL_DATA_EXPORTED`.
- **Không thu thừa:** không lưu CCCD, địa chỉ nhà, ảnh chân dung tài xế.
- **Xoá đúng hạn:** việc dọn dữ liệu hằng đêm (tab 3) là bắt buộc, có cảnh báo nếu không chạy.
- **Xuất dữ liệu của một tài xế** khi người đó yêu cầu: Quản trị chạy được bằng một lệnh, ra file ZIP gồm hồ sơ, chuyến đã chạy, vị trí, đồng ý (việc xuất `DRIVER_DATA_ZIP`).

## Bảo mật ứng dụng

| Rủi ro | Biện pháp |
| --- | --- |
| Chèn mã (SQL, HTML) | Chỉ dùng truy vấn có tham số (JPA, JdbcClient); React tự mã hoá đầu ra; cấm `dangerouslySetInnerHTML` bằng ESLint |
| Dữ liệu đầu vào sai | Bean Validation trên mọi DTO; giới hạn độ dài chuỗi và số phần tử mảng; từ chối trường lạ (`FAIL_ON_UNKNOWN_PROPERTIES`) |
| File tải lên độc hại | Chỉ nhận JPEG/PNG/PDF; kiểm tra nội dung thật (magic bytes) chứ không tin đuôi file; giới hạn kích thước; S3 không công khai |
| Thân yêu cầu quá lớn | Caddy chặn thân quá 2 MB ở `/api/*` bằng `413`; ảnh đi thẳng lên S3 (Đ-72) |
| Lộ thông tin qua lỗi | Lỗi 500 chỉ trả `requestId`; tắt stack trace, trang lỗi mặc định và endpoint Actuator ra ngoài (chỉ `/actuator/health`, cho kiểm tra nội bộ và health check Route 53, Đ-33) |
| Header bảo mật | Caddy thêm `Strict-Transport-Security`, `Content-Security-Policy` chặt (chỉ nguồn của hệ thống, bucket bản đồ và bucket ảnh; `style-src` tạm có `'unsafe-inline'`, Đ-33), `X-Content-Type-Options: nosniff`, `Referrer-Policy: strict-origin-when-cross-origin`, `Permissions-Policy: camera=(self), geolocation=(self)` |
| Gọi từ trang khác | Không bật CORS cho API (cùng tên miền); cookie `SameSite=Lax` + CSRF token |
| Endpoint công khai | Chỉ `/auth/login`, `/p/{code}` (Đ-25) và `/t/{code}` (Đ-47, đã hiện thực ở P22: 30 lần/phút/IP và /mã, mã 22 ký tự base62, `Cache-Control: no-store`, `X-Robots-Tag: noindex`, `Referrer-Policy: no-referrer`); đều có giới hạn số lần gọi. Địa chỉ email khách không vào log, API `outbound-messages` chỉ trả bản che. Email trong sự kiện `CustomerNotificationSettingsChanged` nằm tạm ở `event_publication` (outbox); bản ghi đã hoàn tất được dọn theo cấu hình Modulith, không phải nơi lưu lâu dài. Ngoài API còn `/actuator/health` công khai cho Route 53, chỉ trả trạng thái, kết quả đệm 10 giây (Caddy bỏ chuỗi truy vấn để không lách được đệm) nên gọi lặp lại không đập vào cơ sở dữ liệu; không giới hạn số lần gọi, tạm chấp nhận rủi ro này theo đề xuất của phiên điều phối, chủ dự án chưa xác nhận và đổi được (Đ-33); mã ảnh ngẫu nhiên ≥ 128 bit, hết hạn hoặc không tồn tại đều trả 404 như nhau |
| Thư viện có lỗ hổng | Dependabot cho Maven, npm, Docker (Đ-21), chờ 7 ngày sau khi bản mới phát hành (`cooldown`; Đ-30); pnpm chỉ cài bản đã phát hành ≥ 7 ngày, chặn gói phụ thuộc gián tiếp từ nguồn lạ, không nhận bản hạ mức tin cậy (`minimumReleaseAge`, `blockExoticSubdeps`, `trustPolicy`; Đ-30). Bản vá khẩn chưa đủ 7 ngày: thêm đúng bản đó vào `minimumReleaseAgeExclude`, ghi lý do trong PR; Trivy quét ảnh Docker trong CI, lỗi mức High trở lên thì build lỗi (riêng ảnh `tms-postgres` chỉ chặn lỗ hổng đã có bản vá; Đ-33); cập nhật bản vá Spring Boot trong vòng 2 tuần |
| Khoá bí mật lọt vào repo | gitleaks chạy trước khi commit và trong CI; mọi khoá (kể cả mật khẩu Redis) nằm trong SSM Parameter Store |
| Log chứa dữ liệu cá nhân | Che số điện thoại (`+84****5678`), không ghi toạ độ, mật khẩu, cookie, URL ký sẵn vào log |
| Phân tích mã tĩnh | Semgrep (bộ quy tắc Java, TypeScript, OWASP) chạy trong CI cho mọi pull request |

## Xử lý sự cố bảo mật

1. Phát hiện (cảnh báo đăng nhập bất thường, báo cáo từ người dùng) → ghi sổ sự cố với thời điểm phát hiện.
2. Cô lập: thu hồi phiên liên quan, xoay khoá bị lộ, chặn IP nếu cần.
3. Đánh giá dữ liệu bị ảnh hưởng từ nhật ký thao tác và log truy cập.
4. Báo ngay cho đầu mối của khách hàng; khách hàng thực hiện nghĩa vụ thông báo với cơ quan chức năng và người bị ảnh hưởng theo thời hạn luật định.
5. Khắc phục, viết báo cáo nguyên nhân trong 5 ngày làm việc, đưa vào báo cáo vận hành tháng.
