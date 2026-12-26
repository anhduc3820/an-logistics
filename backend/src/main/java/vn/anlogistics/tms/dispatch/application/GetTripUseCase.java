package vn.anlogistics.tms.dispatch.application;

import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.dispatch.infrastructure.TripStopStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** DSP-01: xem một chuyến ({@code GET /trips/{id}}). Chưa lọc theo chi nhánh (Đ-37). */
@Component
public class GetTripUseCase {

    private final CompanyContext context;
    private final TripStore store;
    private final TripStopStore stopStore;

    GetTripUseCase(CompanyContext context, TripStore store, TripStopStore stopStore) {
        this.context = context;
        this.store = store;
        this.stopStore = stopStore;
    }

    @RequiresPermission(Permission.TRIP_READ)
    @Transactional(readOnly = true)
    public TripViews.TripDetailView handle(UUID tripId) {
        var trip = store.findById(context.requireCompanyId(), tripId)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        return TripViews.detail(store, stopStore, trip);
    }
}
