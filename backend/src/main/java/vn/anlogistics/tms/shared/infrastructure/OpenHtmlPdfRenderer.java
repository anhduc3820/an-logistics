package vn.anlogistics.tms.shared.infrastructure;

import com.openhtmltopdf.outputdevice.helper.BaseRendererBuilder.FontStyle;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Objects;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.shared.PdfRenderer;

/** {@link PdfRenderer} bằng openhtmltopdf (ADR-17); phông TTF lấy từ jar {@code jasperreports-fonts}. */
@Component
public class OpenHtmlPdfRenderer implements PdfRenderer {

    private static final String FONT_FAMILY = "DejaVu Sans";
    private static final String FONT_PATH = "net/sf/jasperreports/fonts/dejavu/";

    @Override
    public byte[] render(String html) {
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

    private static InputStream font(String file) {
        return Objects.requireNonNull(
                OpenHtmlPdfRenderer.class.getClassLoader().getResourceAsStream(FONT_PATH + file),
                "Missing font " + file);
    }
}
