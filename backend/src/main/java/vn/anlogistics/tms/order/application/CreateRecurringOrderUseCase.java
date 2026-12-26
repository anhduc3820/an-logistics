package vn.anlogistics.tms.order.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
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
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** ORD-06: tạo mẫu đơn định kỳ ({@code POST /recurring-orders}, Đ-49). */
@Component
public class CreateRecurringOrderUseCase {

    private final CompanyContext context;
    private final RecurringOrderStore store;
    private final MasterdataApi masterdataApi;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    CreateRecurringOrderUseCase(
            CompanyContext context,
            RecurringOrderStore store,
            MasterdataApi masterdataApi,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events) {
        this.context = context;
        this.store = store;
        this.masterdataApi = masterdataApi;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    @RequiresPermission(Permission.ORDER_WRITE)
    @Transactional
    public RecurringViews.RecurringOrderView handle(RecurringInput in) {
        UUID companyId = context.requireCompanyId();
        UUID actorId = context.currentActor().map(Actor::userId).orElseThrow();
        OrderSupport.requireActiveCustomer(masterdataApi, companyId, in.customerId());
        RecurringOrderSupport.validateDefinition(masterdataApi, companyId, in);
        Instant now = Instant.now(clock);
        var row = new RecurringRow(
                ids.newId(),
                companyId,
                in.name().strip(),
                in.customerId(),
                in.contractId(),
                in.template(),
                in.toSchedule(),
                null,
                null,
                actorId,
                now,
                now,
                0L);
        store.insert(row, actorId);
        events.publishEvent(new AuditRecord(
                companyId, "RECURRING_ORDER_CREATED", "RecurringOrder", row.id(), null, row, null, null));
        return RecurringViews.RecurringOrderView.of(row, null, List.of());
    }
}
