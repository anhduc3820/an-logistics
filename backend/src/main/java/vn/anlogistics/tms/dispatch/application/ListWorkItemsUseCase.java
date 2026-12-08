package vn.anlogistics.tms.dispatch.application;

import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.dispatch.domain.WorkItemStatus;
import vn.anlogistics.tms.dispatch.infrastructure.WorkItemStore;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.PageResult;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** Việc cần xử lý ({@code GET /work-items}): mặc định việc chưa đóng, nặng trước, cũ trước. */
@Component
public class ListWorkItemsUseCase {

    private final CompanyContext context;
    private final WorkItemStore store;

    ListWorkItemsUseCase(CompanyContext context, WorkItemStore store) {
        this.context = context;
        this.store = store;
    }

    @RequiresPermission(Permission.TRIP_READ)
    @Transactional(readOnly = true)
    public PageResult<WorkItemViews.WorkItemView> handle(@Nullable WorkItemStatus status, int page, int size) {
        UUID companyId = context.requireCompanyId();
        return new PageResult<>(
                store.list(companyId, status, page, size).stream()
                        .map(WorkItemViews::view)
                        .toList(),
                page,
                size,
                store.count(companyId, status));
    }
}
