package vn.anlogistics.tms.dispatch.application;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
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

/** Nhận việc cần xử lý ({@code POST /work-items/{id}/assign}); không chỉ người thì là chính mình. */
@Component
public class AssignWorkItemUseCase {

    public record Command(UUID workItemId, @Nullable UUID assigneeUserId, long version) {}

    private final CompanyContext context;
    private final WorkItemStore store;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    AssignWorkItemUseCase(CompanyContext context, WorkItemStore store, Clock clock, ApplicationEventPublisher events) {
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
        UUID assignee = cmd.assigneeUserId() == null ? actorId : cmd.assigneeUserId();
        if (!store.assign(companyId, cmd.workItemId(), cmd.version(), assignee, Instant.now(clock), actorId)) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT);
        }
        var after =
                WorkItemViews.view(store.findById(companyId, cmd.workItemId()).orElseThrow());
        events.publishEvent(new AuditRecord(
                companyId, "WORK_ITEM_ASSIGNED", "WorkItem", cmd.workItemId(), before, after, null, null));
        return after;
    }
}
