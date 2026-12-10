package vn.anlogistics.tms.dispatch.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.dispatch.domain.CorrectionField;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.dispatch.CorrectionApplied;

/** Ghi giá trị mới vào chuyến hoặc điểm dừng và phát {@code CorrectionApplied} trong giao dịch hiện hành (BR-22, Đ-08). */
@Component
class CorrectionApplier {

    private final TripStore trips;
    private final IdGenerator ids;
    private final ApplicationEventPublisher events;

    CorrectionApplier(TripStore trips, IdGenerator ids, ApplicationEventPublisher events) {
        this.trips = trips;
        this.ids = ids;
        this.events = events;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    void apply(
            UUID companyId,
            UUID correctionId,
            UUID tripId,
            @Nullable UUID stopId,
            CorrectionField field,
            @Nullable String oldValue,
            String normalizedNewValue,
            Instant now,
            UUID actorId) {
        if (field.isStopScoped()) {
            trips.applyStopFieldCorrection(
                    companyId, tripId, Objects.requireNonNull(stopId), field, normalizedNewValue, now, actorId);
        } else {
            trips.applyOdometerCorrection(companyId, tripId, field, new BigDecimal(normalizedNewValue), now, actorId);
        }
        events.publishEvent(new CorrectionApplied(
                ids.newId(), now, companyId, correctionId, tripId, stopId, field.name(), oldValue, normalizedNewValue));
    }
}
