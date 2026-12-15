package vn.anlogistics.tms.settlement.application;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import vn.anlogistics.tms.settlement.domain.StatementLineData;
import vn.anlogistics.tms.settlement.domain.StatementTemplate;
import vn.anlogistics.tms.shared.BusinessTime;

/** Nội dung một file bảng kê: phần đầu, bảng ô của mẫu, và cách đổi một ảnh bằng chứng thành đường dẫn. */
record StatementDocument(
        StatementTemplate template,
        String customerName,
        LocalDate periodStart,
        LocalDate periodEnd,
        String versionLabel,
        List<String> headers,
        List<List<StatementTemplate.Cell>> rows,
        Function<StatementLineData.ProofRef, String> photoUrl) {

    static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(BusinessTime.BUSINESS_ZONE);
    private static final Locale VIETNAMESE = Locale.forLanguageTag("vi-VN");

    List<String> headerLines() {
        return List.of(
                "AN LOGISTICS VINA — " + template.title(),
                "Khách hàng: " + customerName,
                "Kỳ từ " + DATE.format(periodStart) + " đến " + DATE.format(periodEnd),
                versionLabel);
    }

    /** Số kiểu Việt Nam: {@code 8.450,5}. */
    static String number(BigDecimal value) {
        var format = new DecimalFormat("#,##0.###", DecimalFormatSymbols.getInstance(VIETNAMESE));
        format.setRoundingMode(RoundingMode.HALF_UP);
        return format.format(value);
    }
}
