package vn.anlogistics.tms.reporting.application;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.reporting.domain.GroupBy;
import vn.anlogistics.tms.reporting.domain.Ratio;

/**
 * Ghi báo cáo ra {@code .xlsx}: một sheet số liệu theo nhóm, một sheet chỉ số. Mọi chữ ghi bằng
 * {@code setCellValue(String)} nên không bao giờ thành công thức.
 */
final class ReportExcelWriter {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private ReportExcelWriter() {}

    static byte[] write(ReportViews.OperationsReport operations, ReportViews.KpiReport kpis) {
        try (var book = new SXSSFWorkbook(100);
                var out = new ByteArrayOutputStream()) {
            operationsSheet(book.createSheet("Tổng hợp"), operations);
            kpiSheet(book.createSheet("Chỉ số"), kpis);
            book.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void operationsSheet(Sheet sheet, ReportViews.OperationsReport report) {
        title(sheet, report.from(), report.to());
        row(
                sheet,
                2,
                dimension(report.groupBy()),
                "Chuyến hoàn thành",
                "Km hợp lệ (%)",
                "Nhập bù (%)",
                "Bằng chứng đúng yêu cầu (%)",
                "Đúng khung giờ (%)",
                "Chuyến có ngoại lệ (%)",
                "Tổng km",
                "Km rỗng",
                "Số ngày xe có chuyến");
        int r = 3;
        for (var line : report.rows()) {
            String label = report.groupBy() == GroupBy.DAY
                    ? LocalDate.parse(line.label()).format(DAY)
                    : line.label();
            row(
                    sheet,
                    r++,
                    label,
                    line.completedTrips(),
                    line.kmValid().percent(),
                    line.backfilled().percent(),
                    line.evidenceComplete().percent(),
                    line.onTime().percent(),
                    line.withException().percent(),
                    line.totalKm(),
                    line.emptyKm(),
                    line.vehicleUsedDays());
        }
        sheet.setColumnWidth(0, 30 * 256);
        for (int c = 1; c < 10; c++) {
            sheet.setColumnWidth(c, 18 * 256);
        }
    }

    private static void kpiSheet(Sheet sheet, ReportViews.KpiReport report) {
        title(sheet, report.from(), report.to());
        row(sheet, 2, "Chỉ số", "Tử số", "Mẫu số", "Tỷ lệ (%)", "Mục tiêu (%)");
        int r = 3;
        row(sheet, r++, "Chuyến hoàn thành", report.completedTrips());
        r = kpi(sheet, r, "Bằng chứng đúng yêu cầu", report.evidenceComplete());
        r = kpi(sheet, r, "Km hợp lệ", report.kmValid());
        r = kpi(sheet, r, "Tỷ lệ nhập bù (tối đa)", report.backfilled());
        r = kpi(sheet, r, "Đúng khung giờ", report.onTime());
        r = kpi(sheet, r, "Giao thành công lần đầu", report.firstAttempt());
        row(sheet, r++, "Đơn khách hẹn lại", report.customerRescheduledOrders());
        r = kpi(sheet, r, "Chứng từ gốc đúng hạn", report.paperworkOnTime());
        r = kpi(sheet, r, "Chuyến có ngoại lệ", report.withException());
        r = kpi(sheet, r, "Sử dụng xe (ngày xe)", report.vehicleUsage());
        r = kpi(sheet, r, "Km rỗng trên tổng km", report.emptyKm());
        r = kpi(sheet, r, "Phút có vị trí thiết bị", report.devicePosition());
        r = kpi(sheet, r, "Sự kiện đồng bộ trong 2 phút", report.syncedWithin2Min());
        row(sheet, r++, "Thời gian điều phối trung vị (phút)", report.dispatchMedianMin());

        r++;
        row(
                sheet,
                r++,
                "Khách hàng",
                "Địa điểm",
                "Số điểm",
                "Chờ trung vị (phút)",
                "Chờ phân vị 90",
                "Bốc/dỡ trung vị (phút)",
                "Bốc/dỡ phân vị 90");
        for (var d : report.durations()) {
            row(
                    sheet,
                    r++,
                    d.customerName(),
                    d.locationName(),
                    d.stops(),
                    d.waitMedianMin(),
                    d.waitP90Min(),
                    d.handlingMedianMin(),
                    d.handlingP90Min());
        }
        r++;
        row(sheet, r++, "Loại ngoại lệ", "Lý do", "Số chuyến");
        for (var x : report.exceptions()) {
            row(sheet, r++, x.type(), x.reasonCode(), x.trips());
        }
        sheet.setColumnWidth(0, 36 * 256);
        for (int c = 1; c < 7; c++) {
            sheet.setColumnWidth(c, 22 * 256);
        }
    }

    private static void title(Sheet sheet, LocalDate from, LocalDate to) {
        row(sheet, 0, "Báo cáo vận hành từ " + from.format(DAY) + " đến " + to.format(DAY));
    }

    private static int kpi(Sheet sheet, int r, String label, ReportViews.Kpi kpi) {
        Ratio value = kpi.value();
        row(sheet, r, label, value.numerator(), value.denominator(), value.percent(), kpi.targetPercent());
        return r + 1;
    }

    private static String dimension(GroupBy groupBy) {
        return switch (groupBy) {
            case DAY -> "Ngày";
            case VEHICLE -> "Xe";
            case DRIVER -> "Tài xế";
            case CUSTOMER -> "Khách hàng";
        };
    }

    /** Giá trị {@code null} để ô trống; số ghi dạng số, còn lại ghi dạng chữ. */
    private static void row(Sheet sheet, int index, @Nullable Object... values) {
        Row row = sheet.createRow(index);
        var list = Arrays.asList(values);
        for (int c = 0; c < list.size(); c++) {
            Object value = list.get(c);
            if (value instanceof Number number) {
                row.createCell(c).setCellValue(number instanceof BigDecimal d ? d.doubleValue() : number.longValue());
            } else if (value != null) {
                row.createCell(c).setCellValue(value.toString());
            }
        }
    }
}
