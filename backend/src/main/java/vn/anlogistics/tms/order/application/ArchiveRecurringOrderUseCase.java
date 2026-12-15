package vn.anlogistics.tms.order.application;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.order.infrastructure.RecurringOrderStore;
import vn.anlogistics.tms.order.infrastructure.RecurringOrderStore.StateChange;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** ORD-06: Lưu trữ mẫu đơn định kỳ ({@code POST /recurring-orders/{id}/archive}). */
@Component
public class ArchiveRecurringOrderUseCase {

    private final CompanyContext context;
    private final RecurringOrderStore store;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    ArchiveRecurringOrderUseCase(
            CompanyContext context, RecurringOrderStore store, Clock clock, ApplicationEventPublisher events) {
        this.context = context;
        this.store = store;
        this.clock = clock;
        this.events = events;
    }

    @RequiresPermission(Permission.ORDER_WRITE)
    @Transactional
    public RecurringViews.RecurringOrderView handle(UUID id, long version) {
        UUID companyId = context.requireCompanyId();
        UUID actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var before = store.find(companyId, id).orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        Instant now = Instant.now(clock);
        if (!store.changeState(companyId, id, version, StateChange.ARCHIVE, actorId, now)) {
            // sai phiên bản hoặc sai trạng thái: phân biệt để giao diện báo đúng
            boolean stale = before.version() != version;
            throw new BusinessRuleViolation(stale ? ErrorCode.VERSION_CONFLICT : ErrorCode.INVALID_STATE_TRANSITION);
        }
        var after = store.find(companyId, id).orElseThrow();
        events.publishEvent(
                new AuditRecord(companyId, "RECURRING_ORDER_ARCHIVE", "RecurringOrder", id, before, after, null, null));
        return RecurringViews.RecurringOrderView.of(
                after, store.findOpenErrors(companyId).get(id), store.findRecentRuns(id, 10));
    }
}
