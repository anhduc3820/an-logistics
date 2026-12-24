package vn.anlogistics.tms.dispatch.application;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.dispatch.domain.WorkItemStatus;
import vn.anlogistics.tms.dispatch.infrastructure.WorkItemStore;
import vn.anlogistics.tms.fleet.FleetApi;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.PageResult;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * Việc cần xử lý ({@code GET /work-items}): mặc định việc chưa đóng, nặng trước, cũ trước. Tên và số điện thoại tài xế
 * đọc lúc xem, không lưu, không cache, không ghi log (Đ-66).
 */
@Component
public class ListWorkItemsUseCase {

    private final CompanyContext context;
    private final WorkItemStore store;
    private final FleetApi fleet;

    ListWorkItemsUseCase(CompanyContext context, WorkItemStore store, FleetApi fleet) {
        this.context = context;
        this.store = store;
        this.fleet = fleet;
    }

    @RequiresPermission(Permission.TRIP_READ)
    @Transactional(readOnly = true)
    public PageResult<WorkItemViews.WorkItemView> handle(@Nullable WorkItemStatus status, int page, int size) {
        UUID companyId = context.requireCompanyId();
        Map<UUID, Optional<FleetApi.DriverContact>> drivers = new HashMap<>();
        return new PageResult<>(
                store.list(companyId, status, page, size).stream()
                        .map(row -> WorkItemViews.view(
                                row,
                                row.driverUserId() == null
                                        ? null
                                        : drivers.computeIfAbsent(
                                                        row.driverUserId(),
                                                        userId -> fleet.findDriverContact(companyId, userId))
                                                .orElse(null)))
                        .toList(),
                page,
                size,
                store.count(companyId, status));
    }
}
