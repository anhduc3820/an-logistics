import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * Sinh hai mẫu bảng kê đối soát theo khách hàng cho Kế toán duyệt ở M3 (P08-T08). Dữ liệu hoàn toàn giả. Đây không
 * phải mã {@code settlement}; mẫu được duyệt là đầu vào của P15-T04.
 */
public final class MauBangKe {

    private static final String CUSTOMER = "Công ty TNHH Khách Hàng Mẫu";
    private static final String PERIOD = "Kỳ từ 01/11/2026 đến 30/11/2026";

    private MauBangKe() {}

    public static void main(String[] args) throws IOException {
        Path dir = Path.of(args.length > 0 ? args[0] : "docs/mau-bang-ke");
        Files.createDirectories(dir);
        write(dir.resolve("bang-ke-mau-1-theo-don.xlsx"), "BẢNG KÊ VẬN CHUYỂN THEO ĐƠN HÀNG", BY_ORDER, ORDERS);
        write(dir.resolve("bang-ke-mau-2-theo-diem.xlsx"), "BẢNG KÊ CHI TIẾT THEO ĐIỂM DỪNG", BY_STOP, STOPS);
    }

    private static final List<String> BY_ORDER = List.of(
            "STT", "Ngày hoàn thành", "Mã đơn", "Mã tham chiếu của khách", "Loại đơn", "Mã chuyến", "Biển số",
            "Loại xe thực dùng", "Nơi lấy", "Nơi giao", "Số điểm dừng", "Km chuyến (chung)", "Số đơn trên chuyến",
            "Km có hàng", "Km rỗng", "Số đêm", "Khối lượng (kg)", "Thể tích (m³)", "Số kiện", "Số pallet", "Giao lại do khách",
            "Giao lại do công ty", "Huỷ muộn", "Đơn hàng hoàn", "Kết quả", "Ghi chú dữ liệu");

    private static final List<String> BY_STOP = List.of(
            "STT", "Mã đơn", "Mã tham chiếu của khách", "Mã chuyến", "Biển số", "Loại điểm", "Địa điểm",
            "Lượt giao", "Giờ đến", "Giờ bắt đầu bốc/dỡ", "Giờ rời đi", "Thời gian chờ (phút)",
            "Thời gian bốc/dỡ (phút)", "Người bốc xếp", "Người nhận thực tế", "Kết quả", "Ảnh bằng chứng",
            "Ghi chú dữ liệu");

    private static final List<List<Object>> ORDERS = List.of(
            List.of(
                    1, at(3, 15, 20), "DH-2611-00012", "PO-7781", "Giao hàng", "CX-2611-00008", "51C-000.01",
                    "Thùng kín 5 tấn", "Kho Long Hậu", "Đại lý Bình Dương; Đại lý Biên Hoà", 3, dec("128.4"), 1,
                    dec("96.2"), dec("32.2"), 0, dec("4850"), dec("18.5"), 220, 8, 0, 0, "Không", "", "Hoàn thành",
                    ""),
            List.of(
                    2, at(9, 18, 5), "DH-2611-00047", "PXK-2209", "Giao hàng", "CX-2611-00031", "51C-000.02",
                    "Thùng bạt 8 tấn", "Kho Long Hậu", "Kho Cần Thơ", 2, dec("342.0"), 2, dec("176.5"), dec("165.5"), 1,
                    dec("7900"), dec("27.0"), 410, 14, 1, 0, "Không", "DH-2611-00052", "Hoàn thành có ngoại lệ",
                    "Có số liệu đã sửa"),
            List.of(
                    3, at(21, 10, 40), "DH-2611-00103", "PO-7902", "Giao hàng", "CX-2611-00066", "51C-000.01",
                    "Thùng kín 5 tấn", "Kho Long Hậu", "Đại lý Tân An", 2, dec("61.8"), 1, "", "", 0, dec("2100"),
                    dec("9.2"), 96, 4, 0, 0, "Có", "", "Đã huỷ", "Thiếu quãng đường thiết bị; nhập bù"));

    private static final List<List<Object>> STOPS = List.of(
            List.of(
                    1, "DH-2611-00012", "PO-7781", "CX-2611-00008", "51C-000.01", "Lấy hàng", "Kho Long Hậu", 1,
                    at(3, 7, 50), at(3, 8, 25), at(3, 9, 40), 35, 70, "Kho", "", "Hoàn thành", "Đường dẫn ảnh", ""),
            List.of(
                    2, "DH-2611-00012", "PO-7781", "CX-2611-00008", "51C-000.01", "Giao hàng", "Đại lý Bình Dương", 1,
                    at(3, 11, 5), at(3, 11, 20), at(3, 12, 10), 15, 45, "Thuê ngoài", "Người nhận A", "Hoàn thành",
                    "Đường dẫn ảnh", ""),
            List.of(
                    3, "DH-2611-00047", "PXK-2209", "CX-2611-00031", "51C-000.02", "Giao hàng", "Kho Cần Thơ", 2,
                    at(9, 15, 10), at(9, 16, 45), at(9, 18, 5), 95, 75, "Tài xế", "Người nhận B",
                    "Hoàn thành có ngoại lệ", "Đường dẫn ảnh", "Có số liệu đã sửa"));

    private static LocalDateTime at(int day, int hour, int minute) {
        return LocalDateTime.of(2026, 11, day, hour, minute);
    }

    private static BigDecimal dec(String value) {
        return new BigDecimal(value);
    }

    private static void write(Path file, String title, List<String> headers, List<List<Object>> rows)
            throws IOException {
        try (Workbook book = new XSSFWorkbook()) {
            Sheet sheet = book.createSheet("Bảng kê");
            CellStyle bold = book.createCellStyle();
            var boldFont = book.createFont();
            boldFont.setBold(true);
            bold.setFont(boldFont);

            CellStyle header = bordered(book);
            header.setFont(boldFont);
            header.setWrapText(true);
            header.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            header.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            CellStyle text = bordered(book);
            text.setWrapText(true);
            CellStyle integer = bordered(book);
            integer.setDataFormat(book.createDataFormat().getFormat("#,##0"));
            CellStyle decimal = bordered(book);
            decimal.setDataFormat(book.createDataFormat().getFormat("#,##0.0"));
            CellStyle date = bordered(book);
            date.setDataFormat(book.createDataFormat().getFormat("dd/mm/yyyy hh:mm"));

            line(sheet, 0, "AN LOGISTICS VINA — " + title, bold);
            line(sheet, 1, "Khách hàng: " + CUSTOMER, null);
            line(sheet, 2, PERIOD, null);
            line(sheet, 3, "BẢN MẪU để Kế toán duyệt — số liệu giả, không dùng để thanh toán", bold);

            Row head = sheet.createRow(5);
            for (int c = 0; c < headers.size(); c++) {
                var cell = head.createCell(c);
                cell.setCellValue(headers.get(c));
                cell.setCellStyle(header);
                sheet.setColumnWidth(c, c == 0 ? 6 * 256 : 18 * 256);
            }
            int r = 6;
            for (var values : rows) {
                if (values.size() != headers.size()) {
                    throw new IllegalStateException("Dòng mẫu lệch số cột: " + values.size() + "/" + headers.size());
                }
                Row row = sheet.createRow(r++);
                for (int c = 0; c < values.size(); c++) {
                    var cell = row.createCell(c);
                    switch (values.get(c)) {
                        case Integer i -> {
                            cell.setCellValue(i);
                            cell.setCellStyle(integer);
                        }
                        case BigDecimal d -> {
                            cell.setCellValue(d.doubleValue());
                            cell.setCellStyle(decimal);
                        }
                        case LocalDateTime t -> {
                            cell.setCellValue(t);
                            cell.setCellStyle(date);
                        }
                        default -> {
                            cell.setCellValue(values.get(c).toString());
                            cell.setCellStyle(text);
                        }
                    }
                }
            }
            sheet.createFreezePane(3, 6);
            sheet.setAutoFilter(new CellRangeAddress(5, r - 1, 0, headers.size() - 1));
            sheet.getPrintSetup().setLandscape(true);
            sheet.setFitToPage(true);
            sheet.getPrintSetup().setFitHeight((short) 0);
            try (OutputStream out = Files.newOutputStream(file)) {
                book.write(out);
            }
        }
    }

    private static CellStyle bordered(Workbook book) {
        CellStyle style = book.createCellStyle();
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
        style.setVerticalAlignment(VerticalAlignment.TOP);
        return style;
    }

    private static void line(Sheet sheet, int index, String value, CellStyle style) {
        var cell = sheet.createRow(index).createCell(0);
        cell.setCellValue(value);
        if (style != null) {
            cell.setCellStyle(style);
        }
    }
}
