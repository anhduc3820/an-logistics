package vn.anlogistics.tms.masterdata.domain;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/**
 * Tính các kỳ bảng kê liên tiếp không hở, không chồng cho kỳ tuần, nửa tháng và tháng có ngày cắt (MDM-05, BR-23,
 * Đ-14). Ngày nghiệp vụ theo múi giờ {@code Asia/Ho_Chi_Minh}.
 */
public final class PeriodCalculator {

    public record PeriodBounds(LocalDate start, LocalDate end) {}

    private PeriodCalculator() {}

    public static void validateAnchorDay(PeriodType type, int anchorDay) {
        if (type == PeriodType.MONTH && (anchorDay < 1 || anchorDay > 28)) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation(
                            "periodAnchorDay", "OUT_OF_RANGE", "Ngày cắt kỳ tháng phải trong khoảng 1..28")));
        }
        if (type == PeriodType.WEEK && (anchorDay < 1 || anchorDay > 7)) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation(
                            "periodAnchorDay", "OUT_OF_RANGE", "Thứ bắt đầu kỳ tuần phải trong khoảng 1..7")));
        }
    }

    public static PeriodBounds periodContaining(LocalDate date, PeriodType type, int anchorDay) {
        validateAnchorDay(type, anchorDay);
        return switch (type) {
            case WEEK -> {
                var targetDow = DayOfWeek.of(anchorDay);
                int diff = (date.getDayOfWeek().getValue() - targetDow.getValue() + 7) % 7;
                var start = date.minusDays(diff);
                yield new PeriodBounds(start, start.plusDays(6));
            }
            case SEMI_MONTH -> {
                if (date.getDayOfMonth() <= 15) {
                    yield new PeriodBounds(date.withDayOfMonth(1), date.withDayOfMonth(15));
                }
                yield new PeriodBounds(date.withDayOfMonth(16), date.withDayOfMonth(date.lengthOfMonth()));
            }
            case MONTH -> {
                var start = date.getDayOfMonth() >= anchorDay
                        ? date.withDayOfMonth(anchorDay)
                        : date.minusMonths(1).withDayOfMonth(anchorDay);
                var end = start.plusMonths(1).minusDays(1);
                yield new PeriodBounds(start, end);
            }
        };
    }

    public static List<PeriodBounds> nextPeriods(LocalDate fromDate, PeriodType type, int anchorDay, int count) {
        var result = new ArrayList<PeriodBounds>(count);
        var current = periodContaining(fromDate, type, anchorDay);
        for (int i = 0; i < count; i++) {
            result.add(current);
            current = periodContaining(current.end().plusDays(1), type, anchorDay);
        }
        return List.copyOf(result);
    }
}
