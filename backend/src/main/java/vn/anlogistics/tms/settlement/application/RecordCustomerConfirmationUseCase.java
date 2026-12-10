package vn.anlogistics.tms.settlement.application;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.masterdata.MasterdataApi;
import vn.anlogistics.tms.settlement.infrastructure.StatementStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** RPT-01: {@code POST /settlement/periods/{id}/customer-confirmation} — ghi ngày khách xác nhận bảng kê. */
@Component
public class RecordCustomerConfirmationUseCase {

    public record Command(
            UUID periodId,
            long version,
            LocalDate confirmedOn,
            @Nullable String confirmedBy,
            @Nullable String note) {}

    private final CompanyContext context;
    private final StatementStore store;
    private final MasterdataApi masterdata;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    RecordCustomerConfirmationUseCase(
            CompanyContext context,
            StatementStore store,
            MasterdataApi masterdata,
            Clock clock,
            ApplicationEventPublisher events) {
        this.context = context;
        this.store = store;
        this.masterdata = masterdata;
        this.clock = clock;
        this.events = events;
    }

    @RequiresPermission(Permission.STATEMENT_MANAGE)
    @Transactional
    public SettlementViews.PeriodView handle(Command cmd) {
        UUID companyId = context.requireCompanyId();
        UUID actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var period = store.findPeriodByIdForUpdate(companyId, cmd.periodId())
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        if (period.version() != cmd.version()) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT);
        }
        var before = SettlementViews.toPeriodView(period, masterdata);
        store.saveCustomerConfirmation(
                companyId, period.id(), cmd.confirmedOn(), cmd.confirmedBy(), cmd.note(), Instant.now(clock), actorId);
        var after = SettlementViews.toPeriodView(
                store.findPeriodById(companyId, period.id()).orElseThrow(), masterdata);
        events.publishEvent(new AuditRecord(
                companyId, "STATEMENT_CUSTOMER_CONFIRMED", "SettlementPeriod", period.id(), before, after, null, null));
        return after;
    }
}
