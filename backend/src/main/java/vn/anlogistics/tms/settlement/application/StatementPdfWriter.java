package vn.anlogistics.tms.settlement.application;

import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import vn.anlogistics.tms.settlement.domain.StatementTemplate.Cell;
import vn.anlogistics.tms.shared.PdfRenderer;

/**
 * Dựng bảng kê PDF: mẫu HTML Thymeleaf rồi {@link PdfRenderer} (ADR-17). Giá trị chỉ đi vào HTML qua {@code th:text}
 * và {@code th:href} nên được thoát ký tự.
 */
@Component
class StatementPdfWriter {

    record Link(String url, String label) {}

    record Td(String text, boolean numeric, List<Link> links) {}

    private final TemplateEngine engine;
    private final PdfRenderer renderer;

    StatementPdfWriter(PdfRenderer renderer) {
        this.renderer = renderer;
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
        return renderer.render(engine.process("statement", context));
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
}
