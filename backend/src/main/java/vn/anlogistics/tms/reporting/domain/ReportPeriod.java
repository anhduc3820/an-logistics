package vn.anlogistics.tms.reporting.domain;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/** Kỳ báo cáo theo ngày giờ Việt Nam, gồm cả hai đầu, tối đa 366 ngày. */
public record ReportPeriod(LocalDate from, LocalDate to) {

    private static final int MAX_DAYS = 366;

    public ReportPeriod {
        if (to.isBefore(from)) {
            throw invalid("RANGE_REVERSED", "Ngày kết thúc phải từ ngày bắt đầu trở đi");
        }
        if (ChronoUnit.DAYS.between(from, to) >= MAX_DAYS) {
            throw invalid("RANGE_TOO_LONG", "Kỳ báo cáo tối đa 366 ngày");
        }
    }

    /** Thiếu ngày thì lấy từ đầu tháng tới hôm nay. */
    public static ReportPeriod of(@Nullable LocalDate from, @Nullable LocalDate to, LocalDate today) {
        LocalDate end = to != null ? to : today;
        return new ReportPeriod(from != null ? from : end.withDayOfMonth(1), end);
    }

    public int days() {
        return (int) ChronoUnit.DAYS.between(from, to) + 1;
    }

    private static BusinessRuleViolation invalid(String code, String message) {
        return new BusinessRuleViolation(ErrorCode.VALIDATION_FAILED, List.of(new FieldViolation("to", code, message)));
    }
}
