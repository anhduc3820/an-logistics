package vn.anlogistics.tms.settlement.application;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.settlement.domain.ReopenRequestStatus;
import vn.anlogistics.tms.settlement.domain.SettlementPeriodPolicy;
import vn.anlogistics.tms.settlement.domain.SettlementPeriodStatus;
import vn.anlogistics.tms.settlement.infrastructure.StatementStore;
import vn.anlogistics.tms.settlement.infrastructure.StatementVersionStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** RPT-02, BR-25, Đ-43e: Ban giám đốc từ chối mở lại kỳ ({@code POST /settlement/reopen-requests/{id}/reject}). */
@Component
public class RejectReopenUseCase {

    public record Command(
            UUID requestId, long version, @Nullable String decisionNote) {}

    private final CompanyContext context;
    private final StatementStore store;
    private final StatementVersionStore versions;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    RejectReopenUseCase(
            CompanyContext context,
            StatementStore store,
            StatementVersionStore versions,
            Clock clock,
            ApplicationEventPublisher events) {
        this.context = context;
        this.store = store;
        this.versions = versions;
        this.clock = clock;
        this.events = events;
    }

    @RequiresPermission(Permission.PERIOD_REOPEN_APPROVE)
    @Transactional
    public SettlementViews.ReopenRequestView handle(Command cmd) {
        UUID companyId = context.requireCompanyId();
        UUID actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var req = versions.findReopenRequestForUpdate(companyId, cmd.requestId())
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        var period = store.findPeriodByIdForUpdate(companyId, req.periodId())
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));

        SettlementPeriodPolicy.assertCanDecideReopen(period.status(), req.status(), req.createdBy(), actorId);

        Instant now = Instant.now(clock);
        if (!versions.decideReopenRequest(
                companyId, req.id(), cmd.version(), ReopenRequestStatus.REJECTED, actorId, now, cmd.decisionNote())) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT);
        }
        versions.updatePeriodStatus(companyId, period.id(), SettlementPeriodStatus.CLOSED, now, actorId);

        var before = SettlementViews.ReopenRequestView.of(req);
        var after = SettlementViews.ReopenRequestView.of(
                versions.findReopenRequest(companyId, req.id()).orElseThrow());
        events.publishEvent(new AuditRecord(
                companyId,
                "PERIOD_REOPEN_REJECTED",
                "PeriodReopenRequest",
                req.id(),
                before,
                after,
                req.reasonCode(),
                cmd.decisionNote()));
        return after;
    }
}
