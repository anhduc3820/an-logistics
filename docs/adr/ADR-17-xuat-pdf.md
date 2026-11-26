# ADR-17: Cách xuất PDF bảng kê và giấy vận tải

- **Ngày:** 2026-11-25
- **Trạng thái:** Chờ thử nghiệm (chọn ở Đợt 6, sau khi khách duyệt mẫu bảng kê ở M3)
- **Thay thế:** –
- **Liên quan:** ADR-10, ADR-13 · Đ-18 · RPT-01, DSP-01 · tab 6

## Bối cảnh

- Bảng kê gửi khách cần bản PDF đúng mẫu đã duyệt. Mẫu cụ thể chỉ có sau khi kế toán và khách duyệt (M3).
- Giấy vận tải in PDF từ web điều phối ở giai đoạn 1 (Đ-18). Danh sách trường bắt buộc cần đối chiếu Nghị định 158/2024 (đã sửa bởi Nghị định 218/2026).
- PDF phải hiện đúng dấu tiếng Việt, bảng nhiều trang, số kiểu Việt Nam.
- Không muốn thêm dịch vụ hạ tầng nếu không cần (ADR-10).

## Quyết định

- **Đã chốt phần khung:**
  - dựng nội dung bằng **mẫu HTML (Thymeleaf)** từ cùng dữ liệu với Excel, rồi chuyển sang PDF;
  - nhúng font có đủ dấu tiếng Việt;
  - một cơ chế dùng cho cả bảng kê lẫn giấy vận tải (`GET /trips/{id}/waybill.pdf`);
  - file lớn tạo bất đồng bộ qua `shared.export_jobs`, lưu lên S3, trả URL ký sẵn.
- **Chưa chọn thư viện chuyển HTML sang PDF.** Báo cáo công nghệ đề xuất openhtmltopdf (bản fork còn bảo trì). Chọn ở Đợt 6 theo tiêu chí dưới.

## Phương án đã xem xét

- **openhtmltopdf (bản fork còn bảo trì):** thư viện Java thuần, chạy trong ứng dụng. Nhưng chỉ hỗ trợ CSS 2.1 cùng một phần CSS 3, nên mẫu phải viết đơn giản.
- **Gotenberg (Chromium trong container):** hiển thị đúng như trình duyệt. Nhưng thêm một container nặng trên máy mức A; **cần ADR mới** vì là hạ tầng mới.
- **JasperReports:** mạnh về báo cáo. Nhưng mẫu riêng (JRXML), không dùng lại được mẫu HTML; nặng.
- **In từ trình duyệt (CSS in ấn):** không cần thư viện. Nhưng không tạo được file gửi khách tự động; kết quả khác nhau giữa các trình duyệt.

## Tiêu chí chọn

Ngoài NFR về thời gian, các tiêu chí dưới là đề xuất, rà lại ở Đợt 6:
- Hiện đúng mẫu bảng kê đã duyệt và mẫu giấy vận tải, gồm dấu tiếng Việt, bảng ngắt trang, lặp tiêu đề bảng.
- Bảng kê một khách một tháng tạo xong dưới 1 phút (NFR).
- Chạy trong giới hạn bộ nhớ của ứng dụng (`-Xmx768m`) cùng lúc với tải thường.
- Còn được duy trì, giấy phép dùng thương mại được.

## Kết quả

*(Chưa có. Điền ở Đợt 6: thư viện đã thử, thời gian tạo, bộ nhớ, ảnh chụp so với mẫu, thư viện được chọn.)*

## Hệ quả

- Đến Đợt 6 chỉ làm Excel (Apache POI streaming). Mẫu HTML viết sớm để kế toán duyệt bố cục.
- Nếu không thư viện Java nào đạt thì cần ADR mới cho Gotenberg, kèm sửa ngân sách bộ nhớ ở tab 1.

## Xem lại khi

- Khách đổi mẫu bảng kê làm thư viện đã chọn không hiển thị được.

## Lịch sử

- 2026-11-25: tạo trong bộ đặc tả, trạng thái Chờ Đợt 6.
- 2026-11-26: mở rộng phạm vi sang giấy vận tải PDF (Đ-18).
