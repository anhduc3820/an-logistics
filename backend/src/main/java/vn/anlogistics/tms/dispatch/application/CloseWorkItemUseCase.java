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
        var before = WorkItemViews.view(WorkItemViews.requireActive(store, companyId, cmd.workItemId(), cmd.version()));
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
