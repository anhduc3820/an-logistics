package vn.anlogistics.tms.order.application;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.order.infrastructure.RecurringOrderStore;
import vn.anlogistics.tms.order.infrastructure.RecurringOrderStore.RunRow;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.BusinessTime;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * ORD-06: xem trước các ngày sẽ sinh đơn ({@code GET /recurring-orders/{id}/preview?days=}) và lỗi của các lần chạy
 * gần đây. Mẫu tạm dừng hoặc đã lưu trữ thì không có ngày nào (BR-32).
 */
@Component
public class PreviewRecurringOrderUseCase {

    static final int MAX_DAYS = 62;

    private final CompanyContext context;
    private final RecurringOrderStore store;
    private final Clock clock;

    PreviewRecurringOrderUseCase(CompanyContext context, RecurringOrderStore store, Clock clock) {
        this.context = context;
        this.store = store;
        this.clock = clock;
    }

    @RequiresPermission(Permission.ORDER_READ)
    @Transactional(readOnly = true)
    public RecurringViews.PreviewView handle(UUID id, int days) {
        UUID companyId = context.requireCompanyId();
        var row = store.find(companyId, id).orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        int span = Math.max(1, Math.min(days, MAX_DAYS));
        LocalDate today = BusinessTime.today(clock);
        LocalDate to = today.plusDays(span - 1L);
        Map<LocalDate, RunRow> runs = store.findRuns(id, today, to).stream()
                .collect(Collectors.toMap(RunRow::pickupDate, Function.identity()));
        var dates = row.archivedAt() != null || row.pausedAt() != null
                ? java.util.List.<LocalDate>of()
                : row.schedule().pickupDates(today, to);
        var preview = dates.stream()
                .map(d -> new RecurringViews.PreviewDay(
                        d,
                        runs.containsKey(d) ? runs.get(d).orderId() : null,
                        runs.containsKey(d) ? runs.get(d).errorCode() : null))
                .toList();
        var errors = store.findRecentRuns(id, 10).stream()
                .filter(r -> r.errorCode() != null && r.orderId() == null)
                .map(r -> new RecurringViews.RunView(r.pickupDate(), null, r.errorCode()))
                .toList();
        return new RecurringViews.PreviewView(preview, errors);
    }
}
