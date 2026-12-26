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

/** Danh sách chuyến ({@code GET /trips}); lọc theo ngày (giờ Việt Nam), trạng thái và một phần mã chuyến. Chưa lọc chi nhánh (Đ-37). */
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
            @Nullable LocalDate date, @Nullable TripStatus status, @Nullable String code, int page, int size) {
        UUID companyId = context.requireCompanyId();
        var from = date == null
                ? null
                : date.atStartOfDay(BusinessTime.BUSINESS_ZONE).toInstant();
        var to = date == null
                ? null
                : date.plusDays(1).atStartOfDay(BusinessTime.BUSINESS_ZONE).toInstant();
        var filter = new TripStore.TripFilter(code == null || code.isBlank() ? null : code.trim(), from, to, status);
        return new PageResult<>(
                store.list(companyId, filter, page, size).stream()
                        .map(row -> TripViews.summary(row.trip(), row.referenceAt()))
                        .toList(),
                page,
                size,
                store.count(companyId, filter));
    }
}
