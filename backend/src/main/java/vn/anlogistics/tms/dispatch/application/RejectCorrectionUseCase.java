package vn.anlogistics.tms.dispatch.application;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.dispatch.domain.CorrectionPolicy;
import vn.anlogistics.tms.dispatch.domain.CorrectionStatus;
import vn.anlogistics.tms.dispatch.infrastructure.CorrectionStore;
import vn.anlogistics.tms.dispatch.infrastructure.WorkItemStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.dispatch.CorrectionRejected;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** BR-22: Kế toán từ chối lần sửa số liệu vượt ngưỡng ({@code POST /corrections/{id}/reject}). */
@Component
public class RejectCorrectionUseCase {

    public record Command(
            UUID correctionId, long version, @Nullable String decisionNote) {}

    private final CompanyContext context;
    private final CorrectionStore corrections;
    private final WorkItemStore workItems;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    RejectCorrectionUseCase(
            CompanyContext context,
            CorrectionStore corrections,
            WorkItemStore workItems,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events) {
        this.context = context;
        this.corrections = corrections;
        this.workItems = workItems;
        this.ids = ids;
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

        CorrectionPolicy.assertCanReject(row.status(), row.createdBy(), actorId);

        Instant now = Instant.now(clock);
        if (!corrections.decide(
                companyId, row.id(), cmd.version(), CorrectionStatus.REJECTED, actorId, now, cmd.decisionNote())) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT);
        }

        workItems.closeBySourceRef(
                companyId,
                "Correction",
                row.id(),
                cmd.decisionNote() != null ? cmd.decisionNote() : "Từ chối sửa số liệu",
                now,
                actorId);

        var before = CorrectionViews.CorrectionView.of(row);
        var after = CorrectionViews.CorrectionView.of(
                corrections.findById(companyId, row.id()).orElseThrow());
        events.publishEvent(new CorrectionRejected(ids.newId(), now, companyId, row.id(), row.tripId()));
        events.publishEvent(new AuditRecord(
                companyId,
                "CORRECTION_REJECTED",
                "Correction",
                row.id(),
                before,
                after,
                row.reasonCode(),
                cmd.decisionNote()));
        return after;
    }
}
