package vn.anlogistics.tms.dispatch.application;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.dispatch.infrastructure.WorkItemStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** Đóng việc cần xử lý kèm ghi chú cách giải quyết ({@code POST /work-items/{id}/close}). */
@Component
public class CloseWorkItemUseCase {

    public record Command(UUID workItemId, String resolutionNote, long version) {}

    private final CompanyContext context;
    private final WorkItemStore store;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    CloseWorkItemUseCase(CompanyContext context, WorkItemStore store, Clock clock, ApplicationEventPublisher events) {
        this.context = context;
        this.store = store;
        this.clock = clock;
        this.events = events;
    }

    @RequiresPermission(Permission.WORKITEM_HANDLE)
    @Transactional
    public WorkItemViews.WorkItemView handle(Command cmd) {
        UUID companyId = context.requireCompanyId();
        UUID actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var row = WorkItemViews.requireActive(store, companyId, cmd.workItemId(), cmd.version());
        if (WorkItemStore.UNDELIVERED_EVENT.equals(row.sourceRefType())) {
            // Đ-62: đóng ở đây thì sự kiện vẫn chưa được nhập hay bỏ qua; việc chỉ đóng theo UndeliveredEventResolved
            throw new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION);
        }
        var before = WorkItemViews.view(row);
        if (!store.close(
                companyId, cmd.workItemId(), cmd.version(), cmd.resolutionNote(), Instant.now(clock), actorId)) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT);
        }
        var after =
                WorkItemViews.view(store.findById(companyId, cmd.workItemId()).orElseThrow());
        events.publishEvent(new AuditRecord(
                companyId, "WORK_ITEM_CLOSED", "WorkItem", cmd.workItemId(), before, after, null, null));
        return after;
    }
}
