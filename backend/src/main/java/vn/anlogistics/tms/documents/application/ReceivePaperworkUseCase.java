package vn.anlogistics.tms.documents.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.documents.domain.Paperwork;
import vn.anlogistics.tms.documents.infrastructure.PaperworkStore;
import vn.anlogistics.tms.order.OrderApi;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** Văn phòng đã nhận chứng từ ({@code POST /paperwork/{orderId}/receive}, BR-20, Đ-42). */
@Service
public class ReceivePaperworkUseCase {

    public record Command(UUID orderId, @Nullable String note, long version) {}

    private final CompanyContext context;
    private final PaperworkStore store;
    private final PaperworkTransitions transitions;
    private final OrderApi orders;
    private final Clock clock;

    ReceivePaperworkUseCase(
            CompanyContext context,
            PaperworkStore store,
            PaperworkTransitions transitions,
            OrderApi orders,
            Clock clock) {
        this.context = context;
        this.store = store;
        this.transitions = transitions;
        this.orders = orders;
        this.clock = clock;
    }

    @RequiresPermission(Permission.PAPERWORK_OFFICE)
    @Transactional
    public PaperworkViews.PaperworkView handle(Command cmd) {
        UUID companyId = context.requireCompanyId();
        UUID actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var before = store.findByOrder(companyId, cmd.orderId())
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        if (before.version() != cmd.version()) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT);
        }
        Instant now = Instant.now(clock);
        var steps = Paperwork.receive(before.status());
        var after = new PaperworkStore.Row(
                before.id(),
                before.orderId(),
                before.customerId(),
                before.driverId(),
                steps.getLast(),
                before.returnRequired(),
                before.collectedAt() == null ? now : before.collectedAt(),
                before.collectedEventId(),
                now,
                actorId,
                before.returnedAt(),
                before.returnedBy(),
                cmd.note() == null ? before.note() : cmd.note(),
                before.version());
        transitions.save(companyId, before, after, steps, actorId);
        var code = orders.dispatchViews(companyId, List.of(cmd.orderId())).stream()
                .findFirst()
                .map(OrderApi.DispatchOrder::code)
                .orElse(null);
        return PaperworkViews.view(store.findByOrder(companyId, cmd.orderId()).orElseThrow(), code);
    }
}
