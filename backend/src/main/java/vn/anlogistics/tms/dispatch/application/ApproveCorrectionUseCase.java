package vn.anlogistics.tms.dispatch.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.dispatch.domain.CorrectionPolicy;
import vn.anlogistics.tms.dispatch.domain.CorrectionStatus;
import vn.anlogistics.tms.dispatch.infrastructure.CorrectionStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.dispatch.infrastructure.WorkItemStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** BR-22: Kế toán duyệt lần sửa số liệu vượt ngưỡng ({@code POST /corrections/{id}/approve}). */
@Component
public class ApproveCorrectionUseCase {

    public record Command(
            UUID correctionId, long version, @Nullable String decisionNote) {}

    private final CompanyContext context;
    private final TripStore trips;
    private final CorrectionStore corrections;
    private final WorkItemStore workItems;
    private final CorrectionApplier applier;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    ApproveCorrectionUseCase(
            CompanyContext context,
            TripStore trips,
            CorrectionStore corrections,
            WorkItemStore workItems,
            CorrectionApplier applier,
            Clock clock,
            ApplicationEventPublisher events) {
        this.context = context;
        this.trips = trips;
        this.corrections = corrections;
        this.workItems = workItems;
        this.applier = applier;
        this.clock = clock;
        this.events = events;
    }

    @RequiresPermission(Permission.EDIT_APPROVE)
    @Transactional
    public CorrectionViews.CorrectionView handle(Command cmd) {
        UUID companyId = context.requireCompanyId();
        UUID actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var row = corrections
                .findByIdForUpdate(companyId, cmd.correctionId())
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        var trip = trips.findByIdForUpdate(companyId, row.tripId())
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));

        CorrectionPolicy.assertCanDecide(
                row.status(), row.createdBy(), actorId, trips.isPeriodLocked(companyId, row.tripId()));

        assertStillCurrent(companyId, row, trip);

        Instant now = Instant.now(clock);
        if (!corrections.decide(
                companyId, row.id(), cmd.version(), CorrectionStatus.APPLIED, actorId, now, cmd.decisionNote())) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT);
        }

        applier.apply(
                companyId,
                row.id(),
                row.tripId(),
                row.stopId(),
                row.field(),
                row.oldValue(),
                row.newValue(),
                now,
                actorId);
        workItems.closeBySourceRef(
                companyId,
                "Correction",
                row.id(),
                cmd.decisionNote() != null ? cmd.decisionNote() : "Đã duyệt sửa số liệu",
                now,
                actorId);

        var before = CorrectionViews.CorrectionView.of(row);
        var after = CorrectionViews.CorrectionView.of(
                corrections.findById(companyId, row.id()).orElseThrow());
        events.publishEvent(new AuditRecord(
                companyId,
                "CORRECTION_APPROVED",
                "Correction",
                row.id(),
                before,
                after,
                row.reasonCode(),
                cmd.decisionNote()));
        return after;
    }

    /** Giá trị đã đổi từ lúc đề nghị thì không áp: người duyệt đã xem một chênh lệch khác (BR-22). */
    private void assertStillCurrent(UUID companyId, CorrectionStore.Row row, TripStore.TripRow trip) {
        CorrectionPolicy.StopSnapshot stop = null;
        if (row.stopId() != null) {
            stop = trips.findStops(companyId, trip.id()).stream()
                    .filter(s -> s.id().equals(row.stopId()))
                    .findFirst()
                    .map(s -> new CorrectionPolicy.StopSnapshot(
                            s.id(), s.arrivedAt(), s.workStartedAt(), s.doneAt(), s.departedAt(), s.handledBy()))
                    .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT));
        }
        var current = new CorrectionPolicy.TripSnapshot(
                trip.status(), false, trip.odometerStartKm(), trips.findOdometerEndKm(companyId, trip.id()));
        // ngưỡng không dùng ở đây: chỉ cần kiểm hợp lệ và giá trị cũ
        var evaluation = CorrectionPolicy.evaluate(current, stop, row.field(), row.newValue(), 100);
        if (!Objects.equals(evaluation.oldValue(), row.oldValue())) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT);
        }
    }
}
