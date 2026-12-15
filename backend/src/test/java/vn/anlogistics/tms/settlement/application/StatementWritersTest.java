package vn.anlogistics.tms.settlement.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import vn.anlogistics.tms.settlement.StatementSamples;
import vn.anlogistics.tms.settlement.domain.ByStopTemplate;
import vn.anlogistics.tms.settlement.domain.StatementTemplate;
import vn.anlogistics.tms.settlement.domain.StatementVersionLine;

class StatementWritersTest {

    private static StatementDocument document(StatementTemplate template, int lines) {
        var data = new ArrayList<StatementVersionLine>();
        for (int i = 1; i <= lines; i++) {
            data.add(StatementSamples.line(i));
        }
        return new StatementDocument(
                template,
                "Công ty TNHH Khách Hàng Mẫu <script>",
                LocalDate.of(2026, 11, 1),
                LocalDate.of(2026, 11, 30),
                "BẢN NHÁP — kỳ chưa chốt",
                template.headers(data),
                template.rows(data),
                proof -> "https://tms.example.vn/p/AAAAAAAAAAAAAAAAAAAAAA");
    }

    @Test
    void excelHasHeadersAndRowsWithPhotoHyperlink() throws IOException {
        byte[] file = StatementExcelWriter.write(document(new ByStopTemplate(), 3));
        try (var book = new XSSFWorkbook(new ByteArrayInputStream(file))) {
            var sheet = book.getSheetAt(0);
            assertThat(sheet.getRow(0).getCell(0).getStringCellValue()).startsWith("AN LOGISTICS VINA");
            assertThat(sheet.getRow(5).getCell(1).getStringCellValue()).isEqualTo("Mã đơn");
            assertThat(sheet.getLastRowNum()).isEqualTo(8);
            assertThat(sheet.getRow(6).getCell(16).getHyperlink().getAddress()).contains("/p/");
        }
    }

    /** NFR: bảng kê một khách một tháng dưới 1 phút. 600 đơn ≈ gấp đôi một tháng của khách lớn nhất. */
    @Test
    void pdfKeepsVietnameseRepeatsHeaderAndFinishesWithinOneMinute() throws IOException {
        for (var code : List.of("STANDARD", "BY_STOP")) {
            var document = document(StatementTemplate.of(code), 600);
            long started = System.nanoTime();
            byte[] file = new StatementPdfWriter(new vn.anlogistics.tms.shared.infrastructure.OpenHtmlPdfRenderer())
                    .write(document);
            long millis = (System.nanoTime() - started) / 1_000_000;
            try (var pdf = Loader.loadPDF(file)) {
                var stripper = new PDFTextStripper();
                var all = stripper.getText(pdf);
                assertThat(all).contains("Khách hàng: Công ty TNHH Khách Hàng Mẫu <script>");
                // Mã đơn có thể xuống dòng trong cột hẹp, nên so sánh sau khi bỏ khoảng trắng
                assertThat(all.replaceAll("\\s", "")).contains("DH-2611-00600");
                var image = new org.apache.pdfbox.rendering.PDFRenderer(pdf).renderImageWithDPI(0, 80);
                javax.imageio.ImageIO.write(
                        image,
                        "png",
                        java.nio.file.Path.of("target", "statement-" + code + ".png")
                                .toFile());
                stripper.setStartPage(2);
                stripper.setEndPage(2);
                assertThat(stripper.getText(pdf)).contains("Mã đơn");
                LoggerFactory.getLogger(getClass())
                        .info(
                                "PDF {}: 600 lines, {} pages, {} KB, {} ms",
                                code,
                                pdf.getNumberOfPages(),
                                file.length / 1024,
                                millis);
            }
            assertThat(millis).isLessThan(60_000);
        }
    }
}
