package vn.anlogistics.tms.settlement.application;

import com.openhtmltopdf.outputdevice.helper.BaseRendererBuilder.FontStyle;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Component;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import vn.anlogistics.tms.settlement.domain.StatementTemplate.Cell;

/**
 * Dựng bảng kê PDF: mẫu HTML Thymeleaf rồi openhtmltopdf, nhúng DejaVu Sans để đủ dấu tiếng Việt (ADR-17). Giá trị
 * chỉ đi vào HTML qua {@code th:text} và {@code th:href} nên được thoát ký tự.
 */
@Component
class StatementPdfWriter {

    private static final String FONT_FAMILY = "DejaVu Sans";
    private static final String FONT_PATH = "net/sf/jasperreports/fonts/dejavu/";

    record Link(String url, String label) {}

    record Td(String text, boolean numeric, List<Link> links) {}

    private final TemplateEngine engine;

    StatementPdfWriter() {
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("statement/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding("UTF-8");
        engine = new TemplateEngine();
        engine.setTemplateResolver(resolver);
    }

    byte[] write(StatementDocument document) {
        var context = new Context();
        context.setVariable("titles", document.headerLines());
        context.setVariable("headers", document.template().headers());
        context.setVariable("rows", cells(document));
        String html = engine.process("statement", context);
        try (var out = new ByteArrayOutputStream()) {
            var builder = new PdfRendererBuilder();
            builder.useFastMode();
            builder.useFont(() -> font("DejaVuSans.ttf"), FONT_FAMILY, 400, FontStyle.NORMAL, true);
            builder.useFont(() -> font("DejaVuSans-Bold.ttf"), FONT_FAMILY, 700, FontStyle.NORMAL, true);
            builder.withHtmlContent(html, null);
            builder.toStream(out);
            builder.run();
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static List<List<Td>> cells(StatementDocument document) {
        var rows = new ArrayList<List<Td>>(document.rows().size());
        for (var row : document.rows()) {
            var tds = new ArrayList<Td>(row.size());
            for (var cell : row) {
                tds.add(
                        switch (cell) {
                            case Cell.Text text -> new Td(text.value(), false, List.of());
                            case Cell.Count count ->
                                new Td(
                                        StatementDocument.number(java.math.BigDecimal.valueOf(count.value())),
                                        true,
                                        List.of());
                            case Cell.Amount amount ->
                                new Td(StatementDocument.number(amount.value()), true, List.of());
                            case Cell.Time time ->
                                new Td(StatementDocument.DATE_TIME.format(time.value()), false, List.of());
                            case Cell.Photos photos -> {
                                var links = new ArrayList<Link>();
                                for (var proof : photos.proofs()) {
                                    links.add(new Link(document.photoUrl().apply(proof), "Ảnh " + (links.size() + 1)));
                                }
                                yield new Td("", false, links);
                            }
                        });
            }
            rows.add(tds);
        }
        return rows;
    }

    private static InputStream font(String file) {
        return Objects.requireNonNull(
                StatementPdfWriter.class.getClassLoader().getResourceAsStream(FONT_PATH + file),
                "Missing font " + file);
    }
}
