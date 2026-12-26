package vn.anlogistics.tms.settlement.domain;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/** Việc còn dở của một kỳ trước khi chốt (BR-24, Đ-71). Chỉ sự kiện chưa xử lý xong mới chặn; còn lại Kế toán xác nhận. */
public record PeriodReadiness(List<Finding> findings) {

    /** Đủ để tìm ra việc cần làm; danh sách đầy đủ nằm ở bảng dòng của kỳ. */
    static final int MAX_ORDERS = 20;

    private static final Set<String> FINAL_STATUSES = Set.of("DONE", "DONE_WITH_ISSUES", "FAILED", "CANCELLED");
    private static final Set<String> DELIVERED = Set.of("DONE", "DONE_WITH_ISSUES");
    private static final Set<String> PAPERWORK_OUTSTANDING = Set.of("NOT_COLLECTED", "COLLECTED_BY_DRIVER");

    public enum Severity {
        BLOCKER,
        WARNING
    }

    public enum Code {
        EVENTS_UNPROCESSED(Severity.BLOCKER),
        PERIOD_NOT_ENDED(Severity.WARNING),
        CORRECTION_PENDING(Severity.WARNING),
        DISCREPANCY_OPEN(Severity.WARNING),
        TRIP_NOT_COMPLETED(Severity.WARNING),
        ORDER_NOT_FINAL(Severity.WARNING),
        TRIP_DATA_ANOMALY(Severity.WARNING),
        PAPERWORK_MISSING(Severity.WARNING),
        HANDLED_BY_MISSING(Severity.WARNING);

        private final Severity severity;

        Code(Severity severity) {
            this.severity = severity;
        }

        public Severity severity() {
            return severity;
        }
    }

    public record OrderRef(UUID orderId, String orderCode) {}

    /**
     * @param count số đơn dính vướng mắc; với {@code EVENTS_UNPROCESSED} là số sự kiện
     * @param periodEnd chỉ có ở {@code PERIOD_NOT_ENDED}
     * @param orders tối đa {@link #MAX_ORDERS} đơn
     */
    public record Finding(
            Code code,
            Severity severity,
            long count,
            @Nullable LocalDate periodEnd,
            List<OrderRef> orders) {}

    /** Vướng mắc đã được xác nhận lúc chốt, để ghi nhật ký. */
    public record Acknowledged(Code code, long count) {}

    /**
     * Dòng bảng kê nhìn từ góc còn thiếu gì.
     *
     * @param orderStatus trạng thái ghi trên dòng
     * @param currentStatus trạng thái hiện tại của đơn; trống khi chưa nhận sự kiện nào từ lúc có trường này
     * @param paperworkStatus trống khi cần chứng từ gốc mà chưa có bước nào được ghi
     */
    public record Line(
            UUID orderId,
            String orderCode,
            String orderStatus,
            @Nullable String currentStatus,
            @Nullable String paperworkStatus,
            boolean handledByMissing,
            boolean tripOpen,
            boolean tripAnomaly,
            boolean correctionPending,
            boolean discrepancyOpen) {}

    public static PeriodReadiness assess(
            LocalDate periodEnd, LocalDate businessToday, long unprocessedEvents, List<Line> lines) {
        var findings = new ArrayList<Finding>();
        if (unprocessedEvents > 0) {
            findings.add(new Finding(
                    Code.EVENTS_UNPROCESSED, Code.EVENTS_UNPROCESSED.severity(), unprocessedEvents, null, List.of()));
        }
        if (!periodEnd.isBefore(businessToday)) {
            findings.add(new Finding(Code.PERIOD_NOT_ENDED, Code.PERIOD_NOT_ENDED.severity(), 1, periodEnd, List.of()));
        }
        addOrders(findings, Code.CORRECTION_PENDING, lines, Line::correctionPending);
        addOrders(findings, Code.DISCREPANCY_OPEN, lines, Line::discrepancyOpen);
        addOrders(findings, Code.TRIP_NOT_COMPLETED, lines, Line::tripOpen);
        addOrders(
                findings,
                Code.ORDER_NOT_FINAL,
                lines,
                l -> l.currentStatus() != null && !FINAL_STATUSES.contains(l.currentStatus()));
        addOrders(findings, Code.TRIP_DATA_ANOMALY, lines, Line::tripAnomaly);
        addOrders(findings, Code.PAPERWORK_MISSING, lines, PeriodReadiness::paperworkMissing);
        addOrders(findings, Code.HANDLED_BY_MISSING, lines, Line::handledByMissing);
        return new PeriodReadiness(List.copyOf(findings));
    }

    /**
     * Chặn khi còn vướng mắc loại chặn, rồi đòi xác nhận từng loại cảnh báo.
     *
     * @return các cảnh báo hiện có, đều đã được xác nhận
     */
    public List<Acknowledged> assertCanClose(List<String> acknowledged) {
        var blockers = violations(f -> f.severity() == Severity.BLOCKER, "period");
        if (!blockers.isEmpty()) {
            throw new BusinessRuleViolation(ErrorCode.PERIOD_NOT_READY, blockers);
        }
        var known = new LinkedHashSet<>(acknowledged);
        var missing = violations(f -> !known.contains(f.code().name()), "acknowledgedWarnings");
        if (!missing.isEmpty()) {
            throw new BusinessRuleViolation(ErrorCode.WARNINGS_NOT_ACKNOWLEDGED, missing);
        }
        return findings.stream().map(f -> new Acknowledged(f.code(), f.count())).toList();
    }

    private List<FieldViolation> violations(Predicate<Finding> filter, String field) {
        return findings.stream()
                .filter(filter)
                .map(f -> new FieldViolation(field, f.code().name(), "Còn " + f.count() + " mục chưa xong"))
                .toList();
    }

    private static boolean paperworkMissing(Line line) {
        return line.paperworkStatus() == null
                ? DELIVERED.contains(line.orderStatus())
                : PAPERWORK_OUTSTANDING.contains(line.paperworkStatus());
    }

    private static void addOrders(List<Finding> findings, Code code, List<Line> lines, Predicate<Line> affected) {
        var hits = lines.stream().filter(affected).toList();
        if (hits.isEmpty()) {
            return;
        }
        findings.add(new Finding(
                code,
                code.severity(),
                hits.size(),
                null,
                hits.stream()
                        .limit(MAX_ORDERS)
                        .map(l -> new OrderRef(l.orderId(), l.orderCode()))
                        .toList()));
    }
}
