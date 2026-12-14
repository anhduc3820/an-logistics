package vn.anlogistics.tms.settlement.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.masterdata.MasterdataApi;
import vn.anlogistics.tms.shared.BusinessTime;

/** Xếp đơn hoàn thành vào kỳ bảng kê theo quy tắc hợp đồng hoặc mặc định công ty (RPT-01, BR-23, Đ-14, Đ-43). */
public final class PeriodAssigner {

    @FunctionalInterface
    public interface PeriodBoundsCalculator {
        MasterdataApi.PeriodBounds calculate(LocalDate businessDate, String periodType, int anchorDay);
    }

    public record PeriodRule(String periodType, int anchorDay, String assignmentRule) {

        public static PeriodRule fromContract(MasterdataApi.ContractPeriodRule contract) {
            return new PeriodRule(contract.periodType(), contract.periodAnchorDay(), contract.assignmentRule());
        }

        public static PeriodRule fromDefaults(String defaultPeriodType, String defaultAssignmentRule) {
            return new PeriodRule(defaultPeriodType, 1, defaultAssignmentRule);
        }
    }

    public record AssignmentDates(
            @Nullable Instant lastDeliveryDoneAt,
            @Nullable Instant firstPickupDoneAt,
            @Nullable Instant paperworkReceivedAt,
            boolean paperworkNotRequired,
            Instant fallbackOccurredAt) {}

    public record Assignment(MasterdataApi.@Nullable PeriodBounds period, boolean lateEntry) {

        public boolean awaitingPaperwork() {
            return period == null;
        }
    }

    private PeriodAssigner() {}

    public static Assignment assign(
            AssignmentDates dates,
            PeriodRule rule,
            PeriodBoundsCalculator calculator,
            Predicate<MasterdataApi.PeriodBounds> isClosed,
            LocalTime dayCutoff) {
        Instant reference = resolveReferenceInstant(dates, rule.assignmentRule());
        if (reference == null) {
            return new Assignment(null, false);
        }
        LocalDate businessDate = BusinessTime.businessDate(reference, dayCutoff);
        var current = calculator.calculate(businessDate, rule.periodType(), rule.anchorDay());
        boolean late = false;
        while (isClosed.test(current)) {
            late = true;
            current = calculator.calculate(current.end().plusDays(1), rule.periodType(), rule.anchorDay());
        }
        return new Assignment(current, late);
    }

    private static @Nullable Instant resolveReferenceInstant(AssignmentDates dates, String assignmentRule) {
        return switch (assignmentRule) {
            case "FIRST_PICKUP_DONE" ->
                dates.firstPickupDoneAt() != null ? dates.firstPickupDoneAt() : dates.fallbackOccurredAt();
            case "PAPERWORK_RECEIVED" -> {
                if (dates.paperworkReceivedAt() != null) {
                    yield dates.paperworkReceivedAt();
                }
                if (dates.paperworkNotRequired()) {
                    yield dates.lastDeliveryDoneAt() != null ? dates.lastDeliveryDoneAt() : dates.fallbackOccurredAt();
                }
                yield null;
            }
            default -> dates.lastDeliveryDoneAt() != null ? dates.lastDeliveryDoneAt() : dates.fallbackOccurredAt();
        };
    }
}
