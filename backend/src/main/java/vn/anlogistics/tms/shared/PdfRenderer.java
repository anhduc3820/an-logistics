package vn.anlogistics.tms.shared;

/**
 * Chuyển HTML (XHTML hợp lệ) thành PDF, nhúng DejaVu Sans để đủ dấu tiếng Việt (ADR-17). Bảng kê (RPT-01) và giấy vận
 * tải (DSP-01, Đ-18) dùng chung. CSS gọi phông bằng {@code font-family: 'DejaVu Sans'}.
 */
public interface PdfRenderer {

    byte[] render(String html);
}
