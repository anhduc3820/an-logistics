package vn.anlogistics.tms.settlement.application;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.masterdata.MasterdataApi;
import vn.anlogistics.tms.settlement.domain.SettlementPeriodPolicy;
import vn.anlogistics.tms.settlement.infrastructure.PeriodDiscrepancyStore;
import vn.anlogistics.tms.settlement.infrastructure.StatementStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** RPT-02, BR-24: Kế toán bỏ qua một sai lệch ({@code POST /settlement/discrepancies/{id}/ignore}; Đ-68). */
@Component
public class IgnoreDiscrepancyUseCase {

    public record Command(
            UUID discrepancyId, long version, @Nullable String note) {}

    private final CompanyContext context;
    private final StatementStore statements;
    private final PeriodDiscrepancyStore store;
    private final MasterdataApi masterdata;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    IgnoreDiscrepancyUseCase(
            CompanyContext context,
            StatementStore statements,
            PeriodDiscrepancyStore store,
            MasterdataApi masterdata,
            Clock clock,
            ApplicationEventPublisher events) {
        this.context = context;
        this.statements = statements;
        this.store = store;
        this.masterdata = masterdata;
        this.clock = clock;
        this.events = events;
    }

    @RequiresPermission(Permission.STATEMENT_MANAGE)
    @Transactional
    public SettlementViews.DiscrepancyView handle(Command cmd) {
        UUID companyId = context.requireCompanyId();
        UUID actorId = context.currentActor().map(Actor::userId).orElseThrow();
        // cùng khoá với listener, chốt và mở lại kỳ: không ai bỏ qua một thay đổi mà mình chưa thấy
        statements.lockCompany(companyId);
        var row = store.find(companyId, cmd.discrepancyId())
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        SettlementPeriodPolicy.assertCanIgnoreDiscrepancy(row.status(), cmd.note());
        if (row.version() != cmd.version()) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT);
        }

        store.ignore(companyId, row.id(), cmd.note(), actorId, Instant.now(clock));

        var before = SettlementViews.toDiscrepancyView(companyId, row, masterdata);
        var after = SettlementViews.toDiscrepancyView(
                companyId, store.find(companyId, row.id()).orElseThrow(), masterdata);
        // gắn vào kỳ để người chỉ có audit.read.settlement cũng xem được (Đ-11)
        events.publishEvent(new AuditRecord(
                companyId,
                "PERIOD_DISCREPANCY_IGNORED",
                "SettlementPeriod",
                row.periodId(),
                before,
                after,
                null,
                cmd.note()));
        return after;
    }
}
