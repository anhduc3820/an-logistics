package vn.anlogistics.tms.settlement.application;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.settlement.domain.ReopenRequestStatus;
import vn.anlogistics.tms.settlement.domain.SettlementPeriodPolicy;
import vn.anlogistics.tms.settlement.domain.SettlementPeriodStatus;
import vn.anlogistics.tms.settlement.domain.StatementVersionLine;
import vn.anlogistics.tms.settlement.infrastructure.PeriodDiscrepancyStore;
import vn.anlogistics.tms.settlement.infrastructure.StatementStore;
import vn.anlogistics.tms.settlement.infrastructure.StatementVersionStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.settlement.PeriodReopened;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** RPT-02, BR-25: Ban giám đốc duyệt mở lại kỳ ({@code POST /settlement/reopen-requests/{id}/approve}). */
@Component
public class ApproveReopenUseCase {

    public record Command(
            UUID requestId, long version, @Nullable String decisionNote) {}

    private final CompanyContext context;
    private final StatementStore store;
    private final StatementVersionStore versions;
    private final SettlementLineMaterializer materializer;
    private final PeriodDiscrepancyStore discrepancies;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    ApproveReopenUseCase(
            CompanyContext context,
            StatementStore store,
            StatementVersionStore versions,
            SettlementLineMaterializer materializer,
            PeriodDiscrepancyStore discrepancies,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events) {
        this.context = context;
        this.store = store;
        this.versions = versions;
        this.materializer = materializer;
        this.discrepancies = discrepancies;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    @RequiresPermission(Permission.PERIOD_REOPEN_APPROVE)
    @Transactional
    public SettlementViews.ReopenRequestView handle(Command cmd) {
        UUID companyId = context.requireCompanyId();
        UUID actorId = context.currentActor().map(Actor::userId).orElseThrow();
        store.lockCompany(companyId);
        var req = versions.findReopenRequestForUpdate(companyId, cmd.requestId())
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        var period = store.findPeriodByIdForUpdate(companyId, req.periodId())
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));

        SettlementPeriodPolicy.assertCanDecideReopen(period.status(), req.status(), req.createdBy(), actorId);

        Instant now = Instant.now(clock);
        if (!versions.decideReopenRequest(
                companyId, req.id(), cmd.version(), ReopenRequestStatus.APPROVED, actorId, now, cmd.decisionNote())) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT);
        }
        versions.updatePeriodStatus(companyId, period.id(), SettlementPeriodStatus.OPEN, now, actorId);

        // Dữ liệu đến trong lúc kỳ đã chốt nằm sẵn ở bảng chiếu: dựng lại để phiên bản sau không thiếu.
        store.listLinesByPeriod(companyId, period.id())
                .forEach(line -> materializer.materializeOrder(companyId, line.orderId(), null));
        discrepancies.resolveOpenOfPeriod(companyId, period.id(), actorId, now);

        var lines = store.listLinesByPeriod(companyId, period.id()).stream()
                .map(l -> new StatementVersionLine(l.orderId(), l.tripId(), l.flags(), l.data()))
                .toList();
        var orderIds = new LinkedHashSet<>(ClosePeriodUseCase.collectOrderIds(lines));
        var tripIds = new LinkedHashSet<>(ClosePeriodUseCase.collectTripIds(lines));
        if (period.currentVersion() > 0) {
            versions.findVersionByNo(companyId, period.id(), period.currentVersion())
                    .ifPresent(v -> {
                        orderIds.addAll(ClosePeriodUseCase.collectOrderIds(v.lines()));
                        tripIds.addAll(ClosePeriodUseCase.collectTripIds(v.lines()));
                    });
        }

        events.publishEvent(new PeriodReopened(
                ids.newId(), now, companyId, period.id(), req.id(), List.copyOf(orderIds), List.copyOf(tripIds)));

        var before = SettlementViews.ReopenRequestView.of(req);
        var after = SettlementViews.ReopenRequestView.of(
                versions.findReopenRequest(companyId, req.id()).orElseThrow());
        events.publishEvent(new AuditRecord(
                companyId,
                "PERIOD_REOPEN_APPROVED",
                "PeriodReopenRequest",
                req.id(),
                before,
                after,
                req.reasonCode(),
                cmd.decisionNote()));
        events.publishEvent(new AuditRecord(
                companyId,
                "PERIOD_REOPENED",
                "SettlementPeriod",
                period.id(),
                SettlementPeriodStatus.REOPEN_REQUESTED,
                SettlementPeriodStatus.OPEN,
                req.reasonCode(),
                cmd.decisionNote()));
        return after;
    }
}
