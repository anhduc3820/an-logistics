package vn.anlogistics.tms.order.application;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.format.DateTimeFormatter;
import java.util.function.Consumer;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.streaming.SXSSFSheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.order.domain.OrderStatus;
import vn.anlogistics.tms.order.domain.OrderType;
import vn.anlogistics.tms.order.infrastructure.OrderStore;
import vn.anlogistics.tms.shared.BusinessTime;

/**
 * Ghi danh sách đơn ra {@code .xlsx} bằng {@link SXSSFWorkbook} (giữ 100 dòng trong bộ nhớ, phần còn lại xả ra đĩa
 * tạm). Nguồn dòng truyền vào dạng callback để không nạp cả danh sách.
 */
final class OrdersExcelWriter {

    static final int WINDOW_ROWS = 100;
    private static final DateTimeFormatter FORMAT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(BusinessTime.BUSINESS_ZONE);
    private static final String[] HEADERS = {
        "Mã đơn",
        "Loại",
        "Trạng thái",
        "Mã tham chiếu",
        "Khối lượng (kg)",
        "Thể tích (m³)",
        "Số kiện",
        "Số pallet",
        "Huỷ muộn",
        "Ngày tạo"
    };

    private OrdersExcelWriter() {}

    /** @param source gọi {@code sink} cho từng dòng; trả số dòng đã ghi */
    static byte[] write(Consumer<Consumer<OrderStore.OrderRow>> source) {
        var workbook = new SXSSFWorkbook(WINDOW_ROWS);
        try (workbook;
                var out = new ByteArrayOutputStream()) {
            SXSSFSheet sheet = workbook.createSheet("Đơn hàng");
            Row header = sheet.createRow(0);
            for (int i = 0; i < HEADERS.length; i++) {
                header.createCell(i).setCellValue(HEADERS[i]);
            }
            CellStyle weight = numberStyle(workbook, "#,##0.00");
            CellStyle volume = numberStyle(workbook, "#,##0.000");
            CellStyle count = numberStyle(workbook, "#,##0");
            int[] rowIndex = {1};
            source.accept(order -> {
                Row row = sheet.createRow(rowIndex[0]++);
                row.createCell(0).setCellValue(order.code());
                row.createCell(1).setCellValue(label(order.type()));
                row.createCell(2).setCellValue(label(order.status()));
                row.createCell(3).setCellValue(order.customerRef() == null ? "" : order.customerRef());
                number(row, 4, order.totalWeightKg(), weight);
                number(row, 5, order.totalVolumeM3(), volume);
                number(row, 6, order.totalPackages(), count);
                number(row, 7, order.totalPallets(), count);
                row.createCell(8).setCellValue(order.lateCancel() ? "Có" : "");
                row.createCell(9).setCellValue(FORMAT.format(order.createdAt()));
            });
            workbook.write(out);
            workbook.dispose();
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static CellStyle numberStyle(Workbook workbook, String format) {
        CellStyle style = workbook.createCellStyle();
        style.setDataFormat(workbook.createDataFormat().getFormat(format));
        return style;
    }

    private static void number(Row row, int column, @Nullable Number value, CellStyle style) {
        if (value != null) {
            var cell = row.createCell(column);
            cell.setCellValue(value.doubleValue());
            cell.setCellStyle(style);
        }
    }

    private static String label(OrderType type) {
        return switch (type) {
            case DELIVERY -> "Giao hàng";
            case RETURN -> "Trả hàng";
            case TRANSFER -> "Chuyển kho";
        };
    }

    private static String label(OrderStatus status) {
        return switch (status) {
            case UNASSIGNED -> "Chờ điều phối";
            case RESCHEDULED -> "Hẹn lại";
            case ASSIGNED -> "Đã gán";
            case PICKING_UP -> "Đang lấy hàng";
            case IN_TRANSIT -> "Đang vận chuyển";
            case PARTIALLY_DONE -> "Hoàn thành một phần";
            case FAILED -> "Thất bại";
            case DONE_WITH_ISSUES -> "Hoàn thành có ngoại lệ";
            case DONE -> "Hoàn thành";
            case CANCELLED -> "Đã huỷ";
        };
    }
}
