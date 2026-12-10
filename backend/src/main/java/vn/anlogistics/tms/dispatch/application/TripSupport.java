package vn.anlogistics.tms.dispatch.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/** Bước chung của các use case sửa chuyến. */
final class TripSupport {

    private TripSupport() {}

    /** Khoá dòng chuyến, kiểm kỳ đã chốt (BR-24) và kiểm phiên bản đã đọc (tab 4 § Sửa đồng thời). */
    static TripStore.TripRow lock(TripStore store, UUID companyId, UUID tripId, long version) {
        var trip = store.findByIdForUpdate(companyId, tripId)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        if (store.isPeriodLocked(companyId, tripId)) {
            throw new BusinessRuleViolation(ErrorCode.PERIOD_CLOSED);
        }
        if (trip.version() != version) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT);
        }
        return trip;
    }

    static void requireValidTimes(@Nullable Instant start, @Nullable Instant end) {
        if (start != null && end != null && !start.isBefore(end)) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation(
                            "plannedEndAt", "INVALID_TIME_WINDOW", "Giờ kết thúc phải sau giờ bắt đầu")));
        }
    }
}
