package vn.anlogistics.tms.dispatch.application;

import java.util.UUID;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;

/** Bước chung của các use case sửa chuyến. */
final class TripSupport {

    private TripSupport() {}

    /** Khoá dòng chuyến và kiểm phiên bản đã đọc (tab 4 § Sửa đồng thời). */
    static TripStore.TripRow lock(TripStore store, UUID companyId, UUID tripId, long version) {
        var trip = store.findByIdForUpdate(companyId, tripId)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        if (trip.version() != version) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT);
        }
        return trip;
    }
}
