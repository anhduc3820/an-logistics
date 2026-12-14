# ADR-15: Tìm địa chỉ qua máy chủ, sau interface; chọn nhà cung cấp bằng thử 50 địa chỉ thật

- **Ngày:** 2026-11-25
- **Trạng thái:** Chờ thử nghiệm (chọn nhà cung cấp ở M1). Phần "qua máy chủ, sau interface" đã chốt (2026-11-27)
- **Thay thế:** –
- **Liên quan:** ADR-09, ADR-20 (cache `geocode`) · BR-10 · MDM-06 · tab 6

## Bối cảnh

- Điều phối tạo địa điểm cho khách (MDM-06) và nhập địa chỉ khi tạo đơn. Địa chỉ ở Việt Nam hay viết tắt, thiếu số nhà, nằm trong khu công nghiệp.
- Ba ứng viên: Google Maps Platform, Vietmap, Goong. Chất lượng, giá và điều khoản lưu kết quả khác nhau; chưa có số liệu với địa chỉ thật của khách.
- Khoá API đặt ở trình duyệt thì ai cũng lấy được và dùng tốn tiền của khách.

## Quyết định

- Trình duyệt gọi `GET /api/v1/geocode`; máy chủ gọi hộ nhà cung cấp qua interface `GeocodingProvider` (`search`, `reverse`) trong phân hệ `masterdata`. Khoá API nằm trong SSM, không bao giờ ra giao diện.
- Ô tìm chờ người dùng ngừng gõ 400 ms và có ít nhất 3 ký tự mới gọi; dùng session token của nhà cung cấp (nếu có) để cả phiên gõ tính là một lượt.
- Kết quả tìm chỉ lưu tạm theo điều khoản của nhà cung cấp được chọn (cache Redis `geocode`, TTL theo điều khoản, ADR-20).
- Toạ độ mà điều phối đã kéo ghim xác nhận và lưu thành Địa điểm là dữ liệu của công ty, dùng lâu dài.
- Resilience4j retry và circuit breaker. Nhà cung cấp lỗi thì điều phối vẫn đặt ghim tay được trên bản đồ.

## Phương án đã xem xét

- **Gọi trực tiếp từ trình duyệt:** ít mã. Nhưng lộ khoá API; không đổi được nhà cung cấp mà không sửa giao diện; không kiểm soát chi phí.
- **Không tìm địa chỉ, chỉ đặt ghim tay:** không tốn phí. Nhưng chậm cho điều phối và dễ sai.
- **Tự dựng Nominatim (OSM):** miễn phí. Nhưng dữ liệu địa chỉ Việt Nam trên OSM thiếu nhiều; thêm một dịch vụ nặng phải vận hành.

## Tiêu chí chọn

Thử cùng **50 địa chỉ thật** của khách (lấy từ khảo sát) trên cả ba nhà cung cấp:
- tỷ lệ kết quả đầu tiên nằm trong 100 m tính từ cổng nhận hàng;
- chi phí dự kiến theo lượng tìm mỗi tháng;
- điều khoản lưu kết quả (được cache bao lâu, được lưu toạ độ không).

## Kết quả

**Chưa chốt:** chưa thử 50 địa chỉ thật (thiếu khoá API và danh sách địa chỉ).

Đã viết adapter Vietmap (P20-T01, 2026-12-14), bật bằng `tms.geocoding.provider=vietmap`, theo tài liệu công khai, chưa gọi thử API thật:
- `autocomplete/v4` không trả toạ độ; máy chủ gọi thêm `place/v4` cho tối đa 5 kết quả đầu, tức tới 6 giao dịch mỗi lần tìm. Không thấy session token.
- Không retry (khác câu "retry và circuit breaker" ở § Quyết định): mỗi lần thử tốn giao dịch và người dùng đang chờ gõ. Có circuit breaker, hết giờ 3 giây mỗi lời gọi.
- Cache `geocode` 1 giờ; chưa thấy điều khoản lưu kết quả của Vietmap, rà lại khi chốt.

## Hệ quả

- Đổi nhà cung cấp chỉ sửa adapter. Bản giả lập dùng danh sách địa chỉ cố định.
- WireMock dùng phản hồi thật đã ghi lại (bỏ thông tin nhạy cảm) cho kiểm thử: bình thường, 5xx, hết giờ, bị giới hạn gọi.
- Cập nhật mục "Chi phí" ở tab 6 khi có kết quả.

## Xem lại khi

- Tỷ lệ địa chỉ phải sửa tay cao; nhà cung cấp tăng giá hoặc đổi điều khoản.

## Lịch sử

- 2026-11-25: tạo trong bộ đặc tả, trạng thái Chờ M1.
- 2026-11-26: cache kết quả tìm chuyển sang Redis `geocode` (ADR-20).
- 2026-11-27: chủ dự án chốt phần "qua máy chủ, sau interface"; việc chọn nhà cung cấp vẫn chờ thử ở M1.
