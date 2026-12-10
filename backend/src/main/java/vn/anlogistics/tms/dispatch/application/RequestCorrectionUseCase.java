package vn.anlogistics.tms.dispatch.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.dispatch.domain.CorrectionField;
import vn.anlogistics.tms.dispatch.domain.CorrectionPolicy;
import vn.anlogistics.tms.dispatch.domain.CorrectionStatus;
import vn.anlogistics.tms.dispatch.infrastructure.CorrectionStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.dispatch.infrastructure.WorkItemStore;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.dispatch.CorrectionRequested;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** BR-22: sửa số liệu sau hoàn thành ({@code POST /trips/{id}/corrections}). */
@Component
public class RequestCorrectionUseCase {

    public record Command(
            UUID tripId,
            @Nullable UUID stopId,
            CorrectionField field,
            String newValue,
            @Nullable String reasonCode,
            @Nullable String reasonText) {}

    private static final String REASON_GROUP = "EDIT";

    private final CompanyContext context;
    private final TripStore trips;
    private final CorrectionStore corrections;
    private final WorkItemStore workItems;
    private final CorrectionApplier applier;
    private final SettingsApi settings;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    RequestCorrectionUseCase(
            CompanyContext context,
            TripStore trips,
            CorrectionStore corrections,
            WorkItemStore workItems,
            CorrectionApplier applier,
            SettingsApi settings,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events) {
        this.context = context;
        this.trips = trips;
        this.corrections = corrections;
        this.workItems = workItems;
        this.applier = applier;
        this.settings = settings;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    @RequiresPermission(Permission.TRIP_EDIT_COMPLETED)
    @Transactional
    public CorrectionViews.CorrectionView handle(Command cmd) {
        UUID companyId = context.requireCompanyId();
        UUID actorId = context.currentActor().map(Actor::userId).orElseThrow();

        var trip = trips.findByIdForUpdate(companyId, cmd.tripId())
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));

        var matchedReason = settings.listActiveReasonCodes(companyId).stream()
                .filter(r -> REASON_GROUP.equals(r.groupCode()) && r.code().equals(cmd.reasonCode()))
                .findFirst();
        CorrectionPolicy.assertReasonProvided(
                cmd.reasonCode(),
                matchedReason.isPresent(),
                matchedReason.map(SettingsApi.ReasonCodeSummary::requiresNote).orElse(false),
                cmd.reasonText());
        String validReasonCode = matchedReason.orElseThrow().code();

        CorrectionPolicy.StopSnapshot stopSnap = null;
        if (cmd.stopId() != null) {
            var stopRow = trips.findStops(companyId, trip.id()).stream()
                    .filter(s -> s.id().equals(cmd.stopId()))
                    .findFirst()
                    .orElseThrow(() -> new BusinessRuleViolation(
                            ErrorCode.VALIDATION_FAILED,
                            List.of(new FieldViolation("stopId", "STOP_NOT_IN_TRIP", "Điểm dừng không thuộc chuyến"))));
            stopSnap = new CorrectionPolicy.StopSnapshot(
                    stopRow.id(),
                    stopRow.arrivedAt(),
                    stopRow.workStartedAt(),
                    stopRow.doneAt(),
                    stopRow.departedAt(),
                    stopRow.handledBy());
        }

        var tripSnap = new CorrectionPolicy.TripSnapshot(
                trip.status(),
                trips.isPeriodLocked(companyId, trip.id()),
                trip.odometerStartKm(),
                trips.findOdometerEndKm(companyId, trip.id()));

        int thresholdPct = settings.get(companyId, SettingKey.EDIT_APPROVAL_THRESHOLD_PCT);
        var eval = CorrectionPolicy.evaluate(tripSnap, stopSnap, cmd.field(), cmd.newValue(), thresholdPct);

        UUID correctionId = ids.newId();
        Instant now = Instant.now(clock);
        corrections.insert(
                correctionId,
                companyId,
                trip.id(),
                cmd.stopId(),
                cmd.field(),
                eval.oldValue(),
                eval.normalizedNewValue(),
                eval.deviationPct(),
                validReasonCode,
                cmd.reasonText(),
                eval.initialStatus(),
                actorId,
                now);

        if (eval.initialStatus() == CorrectionStatus.PENDING_APPROVAL) {
            workItems.openEditApproval(
                    ids.newId(),
                    companyId,
                    trip.id(),
                    cmd.stopId(),
                    correctionId,
                    "Chuyến " + trip.code() + " chờ duyệt sửa " + cmd.field().name(),
                    now);
            events.publishEvent(new CorrectionRequested(
                    ids.newId(),
                    now,
                    companyId,
                    correctionId,
                    trip.id(),
                    trip.code(),
                    cmd.stopId(),
                    cmd.field().name(),
                    eval.oldValue(),
                    eval.normalizedNewValue(),
                    eval.deviationPct(),
                    validReasonCode,
                    actorId));
        } else {
            applier.apply(
                    companyId,
                    correctionId,
                    trip.id(),
                    cmd.stopId(),
                    cmd.field(),
                    eval.oldValue(),
                    eval.normalizedNewValue(),
                    now,
                    actorId);
        }

        var saved = corrections.findById(companyId, correctionId).orElseThrow();
        var view = CorrectionViews.CorrectionView.of(saved);
        events.publishEvent(new AuditRecord(
                companyId,
                eval.requiresApproval() ? "CORRECTION_REQUESTED" : "CORRECTION_APPLIED",
                "Correction",
                correctionId,
                null,
                view,
                validReasonCode,
                cmd.reasonText()));
        return view;
    }
}
