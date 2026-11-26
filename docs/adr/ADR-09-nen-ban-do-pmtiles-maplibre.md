# ADR-09: Nền bản đồ tự lưu dạng PMTiles trên S3, hiển thị bằng MapLibre

- **Ngày:** 2026-11-25
- **Trạng thái:** Đã chốt (2026-11-27)
- **Thay thế:** –
- **Liên quan:** ADR-10, ADR-15 (tìm địa chỉ là việc riêng) · tab 6

## Bối cảnh

- Web điều phối cần bản đồ đội xe và bản đồ chọn địa điểm. Ứng dụng tài xế cần xem điểm đến.
- Máy chủ tile công khai `tile.openstreetmap.org` có [chính sách sử dụng](https://operations.osmfoundation.org/policies/tiles/) cấm ứng dụng dùng nhiều khi chưa xin phép, và không cam kết hoạt động.
- Google Maps hoặc Mapbox làm nền thì tính phí theo lượt tải bản đồ, và ràng buộc điều khoản hiển thị.
- Không muốn chạy thêm một máy chủ tile phải vận hành.

## Quyết định

- Dữ liệu **OpenStreetMap** đóng gói dạng **PMTiles**: cắt vùng Việt Nam từ bản đồ nền Protomaps bằng `pmtiles extract`.
- File đặt trong bucket S3 `…-static` (tiền tố `basemap/` đọc công khai, CORS cho tên miền hệ thống). Trình duyệt chỉ tải phần đang xem bằng HTTP Range.
- Kiểu bản đồ, font, biểu tượng cũng tự lưu trong cùng bucket; không dùng CDN của bên thứ ba.
- Giao diện dùng **MapLibre GL JS** với giao thức `pmtiles://`. Luôn hiện ghi nguồn "© OpenStreetMap contributors" theo giấy phép ODbL.
- Cập nhật file bản đồ mỗi quý bằng việc thủ công có hướng dẫn trong tài liệu vận hành.
- **Dẫn đường** cho tài xế không dùng bản đồ này: mở Google Maps bằng đường dẫn `https://www.google.com/maps/dir/?api=1&destination={lat},{lon}&travelmode=driving`, không phát sinh phí.

## Phương án đã xem xét

- **`tile.openstreetmap.org`:** miễn phí, không phải làm gì. Nhưng vi phạm chính sách khi dùng cho ứng dụng; có thể bị chặn bất cứ lúc nào.
- **Google Maps hoặc Mapbox làm nền:** đẹp, đủ dữ liệu. Nhưng tính phí theo lượt tải; điều khoản ràng buộc; phụ thuộc bên thứ ba.
- **Tự chạy máy chủ tile (TileServer GL, Martin):** linh hoạt. Nhưng thêm một dịch vụ, tốn bộ nhớ trên máy mức A.

## Hệ quả

- Chi phí chỉ vài cent lưu trữ S3 mỗi tháng cộng phí truyền dữ liệu.
- Dữ liệu OSM ở Việt Nam có thể thiếu đường nhỏ hoặc tên khu công nghiệp. Địa điểm của khách vì vậy được điều phối kéo ghim xác nhận (MDM-06), không dựa vào nền bản đồ.
- Không bao giờ dùng `tile.openstreetmap.org` trong mã (CLAUDE.md, AGENTS.md).

## Xem lại khi

- Người dùng phàn nàn bản đồ thiếu dữ liệu tới mức ảnh hưởng việc điều phối.
- Cần dẫn đường trong ứng dụng (giai đoạn sau): việc đó cần dịch vụ chỉ đường riêng, có ADR mới.

## Lịch sử

- 2026-11-25: tạo trong bộ đặc tả, trạng thái Đề xuất.
- 2026-11-27: chủ dự án chốt, trạng thái Đã chốt.
