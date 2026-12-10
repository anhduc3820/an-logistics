package vn.anlogistics.tms.settlement.application;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.settlement.domain.SettlementPeriodPolicy;
import vn.anlogistics.tms.settlement.infrastructure.StatementStore;
import vn.anlogistics.tms.settlement.infrastructure.StatementVersionStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.settlement.PeriodReopenRequested;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** RPT-02, BR-25: Kế toán đề nghị mở lại kỳ đã chốt ({@code POST /settlement/periods/{id}/reopen-requests}). */
@Component
public class RequestReopenUseCase {

    public record Command(
            UUID periodId,
            long version,
            @Nullable String reasonCode,
            @Nullable String reasonText) {}

    private static final String REASON_GROUP = "REOPEN";

    private final CompanyContext context;
    private final StatementStore store;
    private final StatementVersionStore versions;
    private final SettingsApi settings;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    RequestReopenUseCase(
            CompanyContext context,
            StatementStore store,
            StatementVersionStore versions,
            SettingsApi settings,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events) {
        this.context = context;
        this.store = store;
        this.versions = versions;
        this.settings = settings;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    @RequiresPermission(Permission.PERIOD_REOPEN_REQUEST)
    @Transactional
    public SettlementViews.ReopenRequestView handle(Command cmd) {
        UUID companyId = context.requireCompanyId();
        UUID actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var period = store.findPeriodByIdForUpdate(companyId, cmd.periodId())
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        if (period.version() != cmd.version()) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT);
        }

        var matched = settings.listActiveReasonCodes(companyId).stream()
                .filter(r -> REASON_GROUP.equals(r.groupCode()) && r.code().equals(cmd.reasonCode()))
                .findFirst();
        SettlementPeriodPolicy.assertCanRequestReopen(
                period.status(),
                cmd.reasonCode(),
                matched.isPresent(),
                matched.map(SettingsApi.ReasonCodeSummary::requiresNote).orElse(false),
                cmd.reasonText());
        String validReason = matched.orElseThrow().code();

        Instant now = Instant.now(clock);
        if (!versions.markPeriodReopenRequested(companyId, period.id(), cmd.version(), now, actorId)) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT);
        }

        UUID requestId = ids.newId();
        versions.insertReopenRequest(requestId, companyId, period.id(), validReason, cmd.reasonText(), actorId, now);

        events.publishEvent(new PeriodReopenRequested(
                ids.newId(),
                now,
                companyId,
                period.id(),
                requestId,
                period.customerId(),
                period.periodStart(),
                period.periodEnd(),
                validReason,
                actorId));

        var view = SettlementViews.ReopenRequestView.of(
                versions.findReopenRequest(companyId, requestId).orElseThrow());
        events.publishEvent(new AuditRecord(
                companyId,
                "PERIOD_REOPEN_REQUESTED",
                "PeriodReopenRequest",
                requestId,
                null,
                view,
                validReason,
                cmd.reasonText()));
        return view;
    }
}
