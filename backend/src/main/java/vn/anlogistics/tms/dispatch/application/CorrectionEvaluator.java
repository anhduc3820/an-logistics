package vn.anlogistics.tms.dispatch.application;

import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.dispatch.domain.CorrectionField;
import vn.anlogistics.tms.dispatch.domain.CorrectionPolicy;
import vn.anlogistics.tms.dispatch.infrastructure.CorrectionStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStopStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/**
 * Đọc số liệu hiện tại và các lần sửa đã áp của chuyến rồi hỏi {@link CorrectionPolicy}. Lúc đề nghị, lúc duyệt và lúc
 * xem danh sách dùng chung, để ba nơi thấy cùng một giá trị gốc (BR-22, Đ-69).
 */
@Component
class CorrectionEvaluator {

    private final TripStore trips;
    private final TripStopStore stopStore;
    private final CorrectionStore corrections;
    private final SettingsApi settings;

    CorrectionEvaluator(TripStore trips, TripStopStore stopStore, CorrectionStore corrections, SettingsApi settings) {
        this.trips = trips;
        this.stopStore = stopStore;
        this.corrections = corrections;
        this.settings = settings;
    }

    CorrectionPolicy.Evaluation evaluate(
            UUID companyId, TripStore.TripRow trip, @Nullable UUID stopId, CorrectionField field, String newValue) {
        var current = new CorrectionPolicy.Snapshot(
                new CorrectionPolicy.TripSnapshot(
                        trip.status(),
                        trips.isPeriodLocked(companyId, trip.id()),
                        trip.odometerStartKm(),
                        trips.findOdometerEndKm(companyId, trip.id())),
                stopId == null ? null : stop(companyId, trip.id(), stopId));
        return CorrectionPolicy.evaluate(
                current,
                corrections.findAppliedNewestFirst(companyId, trip.id(), stopId),
                field,
                newValue,
                settings.get(companyId, SettingKey.EDIT_APPROVAL_THRESHOLD_PCT),
                LocalTime.parse(settings.get(companyId, SettingKey.BUSINESS_DAY_CUTOFF_TIME)));
    }

    private CorrectionPolicy.StopSnapshot stop(UUID companyId, UUID tripId, UUID stopId) {
        return stopStore.findStops(companyId, tripId).stream()
                .filter(s -> s.id().equals(stopId))
                .findFirst()
                .map(s -> new CorrectionPolicy.StopSnapshot(
                        s.id(), s.arrivedAt(), s.workStartedAt(), s.doneAt(), s.departedAt(), s.handledBy()))
                .orElseThrow(() -> new BusinessRuleViolation(
                        ErrorCode.VALIDATION_FAILED,
                        List.of(new FieldViolation("stopId", "STOP_NOT_IN_TRIP", "Điểm dừng không thuộc chuyến"))));
    }
}
