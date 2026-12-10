package vn.anlogistics.tms.settlement.application;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.apache.poi.common.usermodel.HyperlinkType;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.streaming.SXSSFSheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import vn.anlogistics.tms.settlement.domain.StatementTemplate.Cell;
import vn.anlogistics.tms.shared.BusinessTime;

/** Ghi bảng kê ra {@code .xlsx} bằng {@link SXSSFWorkbook} (tab 6 § Xuất file), cùng bố cục với mẫu đã duyệt. */
final class StatementExcelWriter {

    static final int HEADER_ROW = 5;
    private static final int WINDOW_ROWS = 100;
    private static final int MAX_CELL_CHARS = 32_767;

    private StatementExcelWriter() {}

    static byte[] write(StatementDocument document) {
        try (var book = new SXSSFWorkbook(WINDOW_ROWS);
                var out = new ByteArrayOutputStream()) {
            SXSSFSheet sheet = book.createSheet("Bảng kê");
            var styles = new Styles(book);
            var titles = document.headerLines();
            for (int i = 0; i < titles.size(); i++) {
                var cell = sheet.createRow(i).createCell(0);
                cell.setCellValue(titles.get(i));
                if (i == 0) {
                    cell.setCellStyle(styles.bold);
                }
            }
            var headers = document.template().headers();
            Row head = sheet.createRow(HEADER_ROW);
            for (int c = 0; c < headers.size(); c++) {
                var cell = head.createCell(c);
                cell.setCellValue(headers.get(c));
                cell.setCellStyle(styles.header);
                sheet.setColumnWidth(c, c == 0 ? 6 * 256 : 18 * 256);
            }
            int r = HEADER_ROW + 1;
            for (var values : document.rows()) {
                Row row = sheet.createRow(r++);
                for (int c = 0; c < values.size(); c++) {
                    var cell = row.createCell(c);
                    switch (values.get(c)) {
                        case Cell.Text text -> {
                            cell.setCellValue(text.value());
                            cell.setCellStyle(styles.text);
                        }
                        case Cell.Count count -> {
                            cell.setCellValue(count.value());
                            cell.setCellStyle(styles.integer);
                        }
                        case Cell.Amount amount -> {
                            cell.setCellValue(amount.value().doubleValue());
                            cell.setCellStyle(isWhole(amount.value()) ? styles.integer : styles.decimal);
                        }
                        case Cell.Time time -> {
                            cell.setCellValue(time.value()
                                    .atZone(BusinessTime.BUSINESS_ZONE)
                                    .toLocalDateTime());
                            cell.setCellStyle(styles.dateTime);
                        }
                        case Cell.Photos photos -> {
                            var urls = new ArrayList<String>();
                            photos.proofs()
                                    .forEach(p -> urls.add(document.photoUrl().apply(p)));
                            writeLinks(book, cell, urls, styles);
                        }
                    }
                }
            }
            sheet.createFreezePane(3, HEADER_ROW + 1);
            sheet.setAutoFilter(new CellRangeAddress(HEADER_ROW, Math.max(HEADER_ROW, r - 1), 0, headers.size() - 1));
            sheet.getPrintSetup().setLandscape(true);
            book.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Excel chỉ cho một liên kết mỗi ô: ghi đủ đường dẫn, bấm vào mở đường dẫn đầu. */
    private static void writeLinks(
            Workbook book, org.apache.poi.ss.usermodel.Cell cell, List<String> urls, Styles styles) {
        var value = String.join("\n", urls);
        cell.setCellValue(value.length() > MAX_CELL_CHARS ? value.substring(0, MAX_CELL_CHARS) : value);
        cell.setCellStyle(styles.text);
        if (!urls.isEmpty()) {
            var link = book.getCreationHelper().createHyperlink(HyperlinkType.URL);
            link.setAddress(urls.getFirst());
            cell.setHyperlink(link);
        }
    }

    private static boolean isWhole(BigDecimal value) {
        return value.stripTrailingZeros().scale() <= 0;
    }

    private static final class Styles {
        private final CellStyle bold;
        private final CellStyle header;
        private final CellStyle text;
        private final CellStyle integer;
        private final CellStyle decimal;
        private final CellStyle dateTime;

        private Styles(Workbook book) {
            var boldFont = book.createFont();
            boldFont.setBold(true);
            bold = book.createCellStyle();
            bold.setFont(boldFont);
            header = bordered(book);
            header.setFont(boldFont);
            header.setWrapText(true);
            header.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            header.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            text = bordered(book);
            text.setWrapText(true);
            integer = formatted(book, "#,##0");
            decimal = formatted(book, "#,##0.0##");
            dateTime = formatted(book, "dd/mm/yyyy hh:mm");
        }

        private static CellStyle formatted(Workbook book, String format) {
            var style = bordered(book);
            style.setDataFormat(book.createDataFormat().getFormat(format));
            return style;
        }

        private static CellStyle bordered(Workbook book) {
            var style = book.createCellStyle();
            style.setBorderTop(BorderStyle.THIN);
            style.setBorderBottom(BorderStyle.THIN);
            style.setBorderLeft(BorderStyle.THIN);
            style.setBorderRight(BorderStyle.THIN);
            style.setVerticalAlignment(VerticalAlignment.TOP);
            return style;
        }
    }
}
