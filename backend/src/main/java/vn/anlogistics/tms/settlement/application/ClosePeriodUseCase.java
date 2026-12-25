package vn.anlogistics.tms.settlement.application;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.masterdata.MasterdataApi;
import vn.anlogistics.tms.settlement.domain.Checksum;
import vn.anlogistics.tms.settlement.domain.SettlementPeriodPolicy;
import vn.anlogistics.tms.settlement.domain.StatementLineData;
import vn.anlogistics.tms.settlement.domain.StatementVersionLine;
import vn.anlogistics.tms.settlement.infrastructure.StatementStore;
import vn.anlogistics.tms.settlement.infrastructure.StatementVersionStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.settlement.PeriodClosed;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** RPT-02, BR-24: chốt kỳ thành phiên bản bất biến ({@code POST /settlement/periods/{id}/close}). */
@Component
public class ClosePeriodUseCase {

    /** @param acknowledgedWarnings mã các việc còn dở mà Kế toán đã xem và chấp nhận (Đ-71) */
    public record Command(UUID periodId, long version, List<String> acknowledgedWarnings) {}

    public record CloseResult(SettlementViews.PeriodView period, SettlementViews.VersionSummaryView version) {}

    private final CompanyContext context;
    private final StatementStore store;
    private final StatementVersionStore versions;
    private final PeriodReadinessReader readiness;
    private final MasterdataApi masterdata;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    ClosePeriodUseCase(
            CompanyContext context,
            StatementStore store,
            StatementVersionStore versions,
            PeriodReadinessReader readiness,
            MasterdataApi masterdata,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events) {
        this.context = context;
        this.store = store;
        this.versions = versions;
        this.readiness = readiness;
        this.masterdata = masterdata;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    @RequiresPermission(Permission.PERIOD_CLOSE)
    @Transactional
    public CloseResult handle(Command cmd) {
        UUID companyId = context.requireCompanyId();
        UUID actorId = context.currentActor().map(Actor::userId).orElseThrow();
        store.lockCompany(companyId);
        var period = store.findPeriodByIdForUpdate(companyId, cmd.periodId())
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        if (period.version() != cmd.version()) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT);
        }

        int nextVersionNo = SettlementPeriodPolicy.nextVersionOnClose(period.status(), period.currentVersion());
        // trong khoá công ty: không dòng nào đổi giữa lúc tính và lúc chốt
        var acknowledged = readiness.read(period).assertCanClose(cmd.acknowledgedWarnings());
        var lines = store.listLinesByPeriod(companyId, period.id());
        var snapshotLines = lines.stream()
                .map(l -> new StatementVersionLine(l.orderId(), l.tripId(), l.flags(), l.data()))
                .toList();

        String rawJson = versions.serializeVersionLines(snapshotLines);
        String canonicalJson = Checksum.canonicalizeJson(rawJson);
        String checksum = Checksum.sha256CanonicalJson(canonicalJson);

        Instant now = Instant.now(clock);
        if (!versions.markPeriodClosed(companyId, period.id(), cmd.version(), nextVersionNo, now, actorId)) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT);
        }

        UUID versionId = ids.newId();
        versions.insertVersion(
                versionId,
                companyId,
                period.id(),
                nextVersionNo,
                now,
                actorId,
                snapshotLines.size(),
                checksum,
                canonicalJson);

        var orderIds = collectOrderIds(snapshotLines);
        var tripIds = collectTripIds(snapshotLines);
        events.publishEvent(new PeriodClosed(
                ids.newId(), now, companyId, period.id(), period.customerId(), nextVersionNo, orderIds, tripIds));

        var beforeView = SettlementViews.toPeriodView(period, masterdata);
        var afterView = SettlementViews.toPeriodView(
                store.findPeriodById(companyId, period.id()).orElseThrow(), masterdata);
        var versionSummary = new SettlementViews.VersionSummaryView(
                versionId, period.id(), nextVersionNo, now, actorId, snapshotLines.size(), checksum);

        events.publishEvent(new AuditRecord(
                companyId, "PERIOD_CLOSED", "SettlementPeriod", period.id(), beforeView, afterView, null, null));
        if (!acknowledged.isEmpty()) {
            events.publishEvent(new AuditRecord(
                    companyId,
                    "PERIOD_WARNINGS_ACKNOWLEDGED",
                    "SettlementPeriod",
                    period.id(),
                    null,
                    acknowledged,
                    null,
                    null));
        }
        events.publishEvent(new AuditRecord(
                companyId,
                "STATEMENT_VERSION_CREATED",
                "StatementVersion",
                versionId,
                null,
                versionSummary,
                null,
                null));

        return new CloseResult(afterView, versionSummary);
    }

    static List<UUID> collectOrderIds(List<StatementVersionLine> lines) {
        return lines.stream().map(StatementVersionLine::orderId).distinct().toList();
    }

    static List<UUID> collectTripIds(List<StatementVersionLine> lines) {
        var set = new LinkedHashSet<UUID>();
        for (var l : lines) {
            if (l.tripId() != null) {
                set.add(l.tripId());
            }
            for (StatementLineData.TripSummary t : l.data().trips()) {
                set.add(t.tripId());
            }
            for (StatementLineData.StopDetail s : l.data().stops()) {
                if (s.tripId() != null) {
                    set.add(s.tripId());
                }
            }
        }
        return List.copyOf(set);
    }
}
