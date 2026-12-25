package vn.anlogistics.tms.settlement.application;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.settlement.domain.VersionDiff.LateChanges;
import vn.anlogistics.tms.settlement.infrastructure.PeriodDiscrepancyStore;
import vn.anlogistics.tms.settlement.infrastructure.StatementStore;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.DomainEvent;
import vn.anlogistics.tms.shared.events.settlement.PeriodDiscrepancyDetected;

/**
 * Ghi khác biệt đến sau khi kỳ đã chốt (BR-24, Đ-68). Một thay đổi tới bằng nhiều sự kiện nên mỗi đơn chỉ có một dòng đang
 * mở; dòng đó luôn mang khác biệt hiện tại so với phiên bản đã chốt.
 */
@Component
class PeriodDiscrepancyRecorder {

    private final PeriodDiscrepancyStore store;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    PeriodDiscrepancyRecorder(
            PeriodDiscrepancyStore store, IdGenerator ids, Clock clock, ApplicationEventPublisher events) {
        this.store = store;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    void record(StatementStore.PeriodRow period, UUID orderId, LateChanges late, DomainEvent source) {
        UUID companyId = period.companyId();
        Instant now = Instant.now(clock);
        var open = store.findOpen(companyId, period.id(), orderId);
        if (late.changes().isEmpty()) {
            open.ifPresent(row -> store.resolve(companyId, row.id(), now));
            return;
        }
        String sourceType = source.getClass().getSimpleName();
        if (open.isPresent()) {
            if (!open.get().lineChecksum().equals(late.lineChecksum())) {
                store.updateChanges(companyId, open.get().id(), source.eventId(), sourceType, late, now);
                publish(period, orderId, now);
            }
            return;
        }
        boolean alreadyIgnored = store.findLastIgnored(companyId, period.id(), period.currentVersion(), orderId)
                .filter(row -> row.lineChecksum().equals(late.lineChecksum()))
                .isPresent();
        if (!alreadyIgnored) {
            store.insert(
                    ids.newId(),
                    companyId,
                    period.id(),
                    period.currentVersion(),
                    orderId,
                    source.eventId(),
                    sourceType,
                    late,
                    now);
            publish(period, orderId, now);
        }
    }

    private void publish(StatementStore.PeriodRow period, UUID orderId, Instant now) {
        events.publishEvent(new PeriodDiscrepancyDetected(
                ids.newId(), now, period.companyId(), period.id(), orderId, period.periodStart(), period.periodEnd()));
    }
}
