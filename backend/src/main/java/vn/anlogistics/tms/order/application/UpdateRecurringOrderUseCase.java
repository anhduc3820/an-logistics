package vn.anlogistics.tms.order.application;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.masterdata.MasterdataApi;
import vn.anlogistics.tms.order.application.RecurringViews.RecurringInput;
import vn.anlogistics.tms.order.infrastructure.RecurringOrderStore;
import vn.anlogistics.tms.order.infrastructure.RecurringOrderStore.RecurringRow;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** ORD-06: sửa mẫu đơn định kỳ ({@code PUT /recurring-orders/{id}}). Đơn đã sinh không đổi (Đ-49). */
@Component
public class UpdateRecurringOrderUseCase {

    private final CompanyContext context;
    private final RecurringOrderStore store;
    private final MasterdataApi masterdataApi;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    UpdateRecurringOrderUseCase(
            CompanyContext context,
            RecurringOrderStore store,
            MasterdataApi masterdataApi,
            Clock clock,
            ApplicationEventPublisher events) {
        this.context = context;
        this.store = store;
        this.masterdataApi = masterdataApi;
        this.clock = clock;
        this.events = events;
    }

    @RequiresPermission(Permission.ORDER_WRITE)
    @Transactional
    public RecurringViews.RecurringOrderView handle(UUID id, long version, RecurringInput in) {
        UUID companyId = context.requireCompanyId();
        UUID actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var before = store.find(companyId, id).orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        if (before.archivedAt() != null) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION);
        }
        RecurringOrderSupport.validateDefinition(masterdataApi, companyId, in);
        Instant now = Instant.now(clock);
        var after = new RecurringRow(
                id,
                companyId,
                in.name().strip(),
                in.customerId(),
                in.contractId(),
                in.template(),
                in.toSchedule(),
                before.pausedAt(),
                null,
                before.createdBy(),
                before.createdAt(),
                now,
                version + 1);
        if (!store.update(after, version, actorId, now)) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT);
        }
        events.publishEvent(
                new AuditRecord(companyId, "RECURRING_ORDER_UPDATED", "RecurringOrder", id, before, after, null, null));
        return RecurringViews.RecurringOrderView.of(
                after, store.findOpenErrors(companyId).get(id), store.findRecentRuns(id, 10));
    }
}
