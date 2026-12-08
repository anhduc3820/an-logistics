package vn.anlogistics.tms.dispatch.application;

import java.time.LocalDate;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.dispatch.domain.TripStatus;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.shared.BusinessTime;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.PageResult;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** Danh sách chuyến ({@code GET /trips}); lọc theo ngày (giờ Việt Nam) và trạng thái. Chưa lọc chi nhánh (Đ-37). */
@Component
public class ListTripsUseCase {

    private final CompanyContext context;
    private final TripStore store;

    ListTripsUseCase(CompanyContext context, TripStore store) {
        this.context = context;
        this.store = store;
    }

    @RequiresPermission(Permission.TRIP_READ)
    @Transactional(readOnly = true)
    public PageResult<TripViews.TripSummaryView> handle(
            @Nullable LocalDate date, @Nullable TripStatus status, int page, int size) {
        UUID companyId = context.requireCompanyId();
        var from = date == null
                ? null
                : date.atStartOfDay(BusinessTime.BUSINESS_ZONE).toInstant();
        var to = date == null
                ? null
                : date.plusDays(1).atStartOfDay(BusinessTime.BUSINESS_ZONE).toInstant();
        return new PageResult<>(
                store.list(companyId, from, to, status, page, size).stream()
                        .map(TripViews::summary)
                        .toList(),
                page,
                size,
                store.count(companyId, from, to, status));
    }
}
