# 6. Tích hợp bên ngoài

Giai đoạn 1 có năm điểm tích hợp, mỗi điểm nằm sau một interface trong phân hệ sở hữu và có bản giả lập để kiểm thử. Khoá truy cập của mọi dịch vụ nằm trong SSM Parameter Store, đứng tên tài khoản của khách hàng.

| Tích hợp | Interface | Phân hệ | Bản giả lập | Chi phí giai đoạn 1 |
| --- | --- | --- | --- | --- |
| Thiết bị giám sát hành trình (GSHT) | `VehiclePositionProvider` | tracking | `SimulatedPositionProvider` chạy xe giả theo tuyến mẫu | Theo nhà cung cấp, xác nhận ở M2 |
| Tìm địa chỉ | `GeocodingProvider` | masterdata | Danh sách địa chỉ cố định | Trong hạn mức miễn phí |
| Nền bản đồ | (file tĩnh, không có mã máy chủ) | – | – | Vài cent lưu trữ S3 |
| Thông báo đẩy | `PushSender` | notification | Ghi vào bộ nhớ để kiểm tra | Miễn phí |
| Lưu file | `FileStorage` | shared | Thư mục tạm trên máy | Theo dung lượng S3 |

## Thiết bị giám sát hành trình

Thiết bị đã lắp trên xe là nguồn vị trí liên tục duy nhất của giai đoạn 1, nên đây là tích hợp có rủi ro cao nhất và phải thử ngay tuần 2–4.

```java
public interface VehiclePositionProvider {
  /** Vị trí mới từ sau con trỏ; nhà cung cấp không hỗ trợ con trỏ thì hỏi "vị trí hiện tại" của mọi xe. */
  PositionBatch fetch(ProviderCursor cursor);
  /** Quãng đường xe đã chạy trong khoảng thời gian, nếu nhà cung cấp có; không có thì tự tính từ các điểm đã lưu. */
  Optional<BigDecimal> distanceKm(String deviceId, Instant from, Instant to);
}
```

- **Ghép xe:** bảng `tracking.device_mappings (device_id, vehicle_id, plate, active_from, active_to)` (DDL ở Đ-05). Mặc định ghép theo biển số đã chuẩn hoá (bỏ dấu cách, gạch, chấm, viết hoa); thiết bị chuyển sang xe khác thì đóng bản ghi cũ.
- **Chu kỳ:** 30 giây (tham số `tracking.poll_interval_s`). Mỗi lần hỏi: chuẩn hoá về `LocationPoint`, ghi theo lô bằng `INSERT … ON CONFLICT DO NOTHING`, cập nhật `vehicle_last_positions`, đẩy tin `position` ra luồng SSE.
- **Lỗi và giới hạn:** Resilience4j retry (3 lần, lùi theo cấp số nhân) và circuit breaker; tôn trọng giới hạn số lần gọi của nhà cung cấp. Xe đang có chuyến mà không có vị trí mới quá [tracking.stale_alert_min = 10] phút thì `tracking` phát sự kiện `VehiclePositionStale`, `dispatch` nhận và tạo việc cần xử lý `DATA_ANOMALY` (Đ-24); toàn bộ nguồn mất quá 15 phút thì cảnh báo vận hành.
- **Quãng đường chuyến:** `tracking` nhận `TripCompleted` (mang mốc đến/rời từng điểm), tính quãng đường cả chuyến và từng chặng bằng `distanceKm` (không có thì `ST_Length` trên điểm đã lưu), rồi phát `TripDistanceMeasured`. `execution` dùng kết quả này cho BR-14 và km có hàng/rỗng (Đ-24).
- **Dữ liệu gốc:** lưu 1% phản hồi gốc (đã bỏ thông tin nhạy cảm) trong 7 ngày để đối chiếu khi có sai lệch (`tracking.provider_raw_samples`).
- **Không có API:** cấu hình `tracking.provider=none`; bản đồ hiện vị trí điện thoại tại thao tác gần nhất kèm thời điểm; km có hàng/rỗng để trống và gắn cờ.

Câu hỏi cần nhà cung cấp trả lời trước M2:

- [ ] API dạng gì (REST hỏi định kỳ, đẩy webhook, WebSocket)? Có môi trường thử không?
- [ ] Xác thực bằng gì, khoá có hết hạn không, giới hạn số lần gọi mỗi phút?
- [ ] Chu kỳ dữ liệu của thiết bị và độ trễ từ xe tới API?
- [ ] Trường trả về: biển số hay mã thiết bị, toạ độ, tốc độ, hướng, trạng thái máy, số km tích luỹ?
- [ ] Có truy vấn lịch sử và quãng đường theo khoảng thời gian không?
- [ ] Phí sử dụng API, cam kết hoạt động, đầu mối kỹ thuật?

## Tìm địa chỉ

```java
public interface GeocodingProvider {
  List<AddressCandidate> search(String query, @Nullable LatLng near, String sessionToken);
  Optional<AddressCandidate> reverse(LatLng point);
}
```

- Trình duyệt gọi `GET /api/v1/geocode`, máy chủ gọi hộ nhà cung cấp; khoá API không bao giờ xuất hiện ở giao diện.
- Ô tìm chờ người dùng ngừng gõ 400 ms và có ít nhất 3 ký tự mới gọi; dùng session token của nhà cung cấp (nếu có) để cả phiên gõ tính là một lượt.
- Kết quả tìm kiếm chỉ lưu tạm theo điều khoản của nhà cung cấp được chọn (cache Redis `geocode`, TTL theo điều khoản, ADR-20). Toạ độ mà điều phối đã kéo ghim xác nhận và lưu thành Địa điểm là dữ liệu của công ty, dùng lâu dài.
- Địa chỉ nhập tay trong đơn cũng đặt được ghim (Đ-75): tìm qua `/geocode`, kéo ghim hoặc nhập toạ độ, lưu ở `order_points.geo`. Bản đồ hoặc dịch vụ tìm hỏng thì đơn vẫn lưu được.
- Chọn nhà cung cấp ở M1 (Google Maps, Vietmap, Goong) bằng cách thử 50 địa chỉ thật của khách: tỷ lệ tìm đúng trong 100 m tính từ cổng, chi phí dự kiến, điều khoản lưu dữ liệu.

## Nền bản đồ

- Dữ liệu OpenStreetMap đóng gói dạng PMTiles bằng công cụ `pmtiles extract`, cắt vùng Việt Nam từ bản đồ nền Protomaps. File nặng vài trăm MB, đặt trong bucket `…-static` trên S3, bật CORS cho tên miền của hệ thống; trình duyệt chỉ tải phần đang xem bằng HTTP Range.
- Kiểu bản đồ, font và biểu tượng cũng tự lưu trong cùng bucket; không phụ thuộc CDN của bên thứ ba.
- Giao diện dùng MapLibre GL JS với giao thức `pmtiles://`. Luôn hiện ghi nguồn "© OpenStreetMap contributors" theo giấy phép ODbL.
- Cập nhật file bản đồ mỗi quý bằng một việc thủ công có hướng dẫn trong tài liệu vận hành.
- Dẫn đường cho tài xế không dùng bản đồ này: ứng dụng mở Google Maps bằng đường dẫn `https://www.google.com/maps/dir/?api=1&destination={lat},{lon}&travelmode=driving`, không phát sinh phí.

## Thông báo đẩy

- Thư viện Web Push cho Java (VAPID, mã hoá RFC 8291) bọc trong `PushSender`. Đây là thư viện nhỏ, nên chọn ở Đợt 0 giữa `dev.blanke.webpush` và `zerodep-web-push-java` theo tình trạng bảo trì lúc đó; đổi thư viện chỉ sửa một lớp.
- Gửi bất đồng bộ từ nơi nhận sự kiện; `TTL` 1 giờ cho chuyến mới, 5 phút cho SOS; `Urgency: high` cho SOS và huỷ chuyến.
- Điều phối trên máy tính cũng đăng ký Web Push để nhận SOS khi đang ở tab khác; trong màn hình điều phối, SOS còn hiện qua SSE kèm âm thanh.
- Vỏ iOS (P23, Đ-55): kênh APNs trong cùng cổng `PushSender`, `ApnsPushSender` gọi `api.push.apple.com` (HTTP/2, JWT ES256 ký bằng khoá `.p8`, dùng lại 50 phút; `api.sandbox.push.apple.com` khi thử). Chỉ dùng thư viện chuẩn của JDK. `410` và `400 BadDeviceToken` là đăng ký không còn.
- SOS được đẩy tới mọi người có quyền `workitem.handle` cộng danh sách trực `sos.oncall_user_ids`; nếu chưa ai nhận sau `sos.escalate_after_min` phút thì `dispatch` phát `SosEscalated` và `notification` đẩy thêm cho người có quyền `sos.escalation` (Đ-19).

## Thông báo ra ngoài (ADR-28, Đ-47, Đ-54; email đã có mã ở P22, Zalo ZNS chưa)

- `OutboundMessageSender` có bản giả lập. `SesEmailSender` (Amazon SES, mẫu Thymeleaf tiếng Việt, tên miền có DKIM/SPF/DMARC); `ZaloZnsSender` chỉ bật khi khách có Official Account và mẫu tin đã duyệt. WeChat không tích hợp: giao diện có nút sao chép đường dẫn theo dõi.
- Cấu hình: `tms.mail.sender` = `none` (mặc định) / `memory` (kiểm thử, chạy cục bộ; prod không được dùng) / `ses`; `tms.mail.from` là địa chỉ gửi (thuộc tên miền của môi trường); biến môi trường `TMS_MAIL_SENDER`, `TMS_MAIL_FROM` lấy từ tham số SSM `config/mail-sender` (do Terraform đặt), `config/mail-from`. Thông tin đăng nhập AWS lấy từ vai trò của máy.
- Gửi bất đồng bộ từ listener, idempotent theo `(event_id, recipient, channel)`; thư bị trả về do SES chặn, ứng dụng chưa ghi nhận.
- Không log địa chỉ email, số điện thoại ở dạng đầy đủ.

## Xuất file

- Excel: Apache POI chế độ streaming (`SXSSFWorkbook`), định dạng số và ngày kiểu Việt Nam. Mỗi mẫu bảng kê là một lớp `StatementTemplate` (tối đa 2 mẫu ở giai đoạn 1).
- PDF: dựng từ cùng dữ liệu bằng mẫu HTML (Thymeleaf) rồi chuyển sang PDF, nhúng font có đủ dấu tiếng Việt. Chọn thư viện chuyển đổi ở Đợt 6 sau khi có mẫu bảng kê đã duyệt ở M3 (ADR-17). Cùng cơ chế này in giấy vận tải `GET /trips/{id}/waybill.pdf` (Đ-18).
- File lớn (bảng kê tháng) tạo bất đồng bộ qua `shared.export_jobs`, lưu lên S3 và trả đường dẫn ký sẵn hết hạn sau 1 giờ; giao diện theo dõi bằng `GET /exports/{id}` (Đ-26); mục tiêu dưới 1 phút cho một khách một tháng (NFR). File xuất nằm ở bucket `…-proofs`, tiền tố `exports/`, tự xoá sau 7 ngày (Đ-35). Xuất danh sách đơn (ORD-05) tạo file ngay trong yêu cầu, tối đa 100.000 dòng (Đ-35).
- Đường dẫn ảnh trong bảng kê là đường dẫn qua máy chủ `/p/{mã ngẫu nhiên}` có hạn [statement.photo_link_days = 90] ngày, không phải đường dẫn S3 trực tiếp. Đây là endpoint công khai có giới hạn số lần gọi; Caddy chuyển `/p/*` vào ứng dụng (Đ-25).

## Kiểm thử tích hợp

- WireMock giả API thiết bị và dịch vụ tìm địa chỉ, dùng phản hồi thật đã ghi lại ở M2 (bỏ thông tin nhạy cảm).
- RustFS trong Testcontainers cho S3 (Đ-30); container Redis cho cache và kênh tin (ADR-20).
- Mỗi adapter có bài kiểm thử cho: phản hồi bình thường, lỗi 5xx, hết giờ chờ, dữ liệu thiếu trường, bị giới hạn số lần gọi.
