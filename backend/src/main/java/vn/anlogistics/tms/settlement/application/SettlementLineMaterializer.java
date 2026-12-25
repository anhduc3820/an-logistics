package vn.anlogistics.tms.settlement.application;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.masterdata.MasterdataApi;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.settlement.domain.LineFlags;
import vn.anlogistics.tms.settlement.domain.PeriodAssigner;
import vn.anlogistics.tms.settlement.domain.StatementLineAssembler;
import vn.anlogistics.tms.settlement.domain.StatementVersionLine;
import vn.anlogistics.tms.settlement.domain.VersionDiff;
import vn.anlogistics.tms.settlement.infrastructure.StatementStore;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.DomainEvent;

/**
 * Dựng hoặc cập nhật dòng bảng kê của một đơn từ bảng chiếu sự kiện nội bộ và xếp kỳ theo BR-23 (ADR-13, Đ-43).
 */
@Component
class SettlementLineMaterializer {

    private final StatementStore store;
    private final MasterdataApi masterdata;
    private final SettingsApi settings;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;
    private final PeriodDiscrepancyRecorder discrepancies;

    SettlementLineMaterializer(
            StatementStore store,
            MasterdataApi masterdata,
            SettingsApi settings,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events,
            PeriodDiscrepancyRecorder discrepancies) {
        this.store = store;
        this.masterdata = masterdata;
        this.settings = settings;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
        this.discrepancies = discrepancies;
    }

    /**
     * Dựng lại dòng của một đơn. Kỳ đã chốt thì dòng giữ nguyên, khác biệt được ghi kèm {@code source} (BR-24, Đ-68);
     * {@code source} chỉ trống khi dựng lại lúc mở kỳ.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    void materializeOrder(UUID companyId, UUID orderId, @Nullable DomainEvent source) {
        var snapOpt = store.findOrderSnapshot(companyId, orderId);
        if (snapOpt.isEmpty() || snapOpt.get().order() == null) {
            return;
        }
        var snap = snapOpt.get();
        var order = Objects.requireNonNull(snap.order());
        var existingOpt = store.findLineByOrder(companyId, orderId);

        if (!StatementLineAssembler.shouldMaterialize(order, snap.lateCancel(), existingOpt.isPresent())) {
            return;
        }

        // Kỳ giữ nguyên khi dòng đã vào kỳ muộn hoặc kỳ từng được chốt; còn lại thì xếp lại theo mốc mới nhất (BR-23).
        UUID pinnedPeriodId = null;
        StatementStore.PeriodRow closedPeriod = null;
        if (existingOpt.isPresent() && existingOpt.get().periodId() != null) {
            UUID assignedPeriodId = existingOpt.get().periodId();
            var existingPeriod = store.findPeriodById(companyId, assignedPeriodId);
            if (existingPeriod.isPresent() && existingPeriod.get().status().isClosed()) {
                closedPeriod = existingPeriod.get();
            } else if (existingOpt.get().flags().contains(LineFlags.LATE_ENTRY)
                    || existingPeriod.map(p -> p.currentVersion() > 0).orElse(false)) {
                pinnedPeriodId = assignedPeriodId;
            }
        }

        Map<UUID, String> locationNames = new HashMap<>();
        for (var pt : order.points()) {
            if (pt.locationId() != null && !locationNames.containsKey(pt.locationId())) {
                masterdata
                        .findLocationName(companyId, pt.locationId())
                        .ifPresent(name -> locationNames.put(pt.locationId(), name));
            }
        }

        var tripInputs = store.findTripSnapshots(companyId, snap.tripIds()).stream()
                .map(ts -> {
                    String vehicleTypeName = null;
                    if (ts.trip() != null && ts.trip().vehicleTypeId() != null) {
                        vehicleTypeName = masterdata
                                .findVehicleType(companyId, ts.trip().vehicleTypeId())
                                .map(MasterdataApi.VehicleTypeInfo::name)
                                .orElse(null);
                    }
                    return new StatementLineAssembler.TripSnapshotInput(
                            ts.tripId(), ts.trip(), ts.factsRevision(), ts.facts(), ts.edited(), vehicleTypeName);
                })
                .toList();

        var orderInput = new StatementLineAssembler.OrderSnapshotInput(
                order,
                snap.cancelReasonCode(),
                snap.lateCancel(),
                snap.stopTasks(),
                snap.paperworkStatus(),
                snap.paperworkReceivedAt(),
                locationNames);

        if (closedPeriod != null) {
            // Dòng của kỳ đã chốt không được sửa (Đ-43): chỉ ghi khác biệt để Kế toán quyết
            var stored = existingOpt.get();
            var rebuilt = StatementLineAssembler.assemble(
                    orderInput, tripInputs, stored.flags().contains(LineFlags.LATE_ENTRY));
            var changes = VersionDiff.lateChanges(
                    new StatementVersionLine(orderId, stored.tripId(), stored.flags(), stored.data()),
                    new StatementVersionLine(orderId, rebuilt.latestTripId(), rebuilt.flags(), rebuilt.data()));
            discrepancies.record(closedPeriod, orderId, changes, Objects.requireNonNull(source));
            return;
        }

        var preliminary = StatementLineAssembler.assemble(orderInput, tripInputs, false);
        Instant now = Instant.now(clock);

        UUID periodId;
        boolean lateEntry;
        if (pinnedPeriodId != null) {
            periodId = pinnedPeriodId;
            lateEntry = existingOpt.get().flags().contains(LineFlags.LATE_ENTRY);
        } else {
            var rule = resolveRule(companyId, order.contractId());
            var assignment = PeriodAssigner.assign(
                    preliminary.assignmentDates(),
                    rule,
                    masterdata::calculatePeriod,
                    bounds -> store.findPeriod(companyId, order.customerId(), order.contractId(), bounds.start())
                            .map(p -> p.status().isClosed())
                            .orElse(false),
                    LocalTime.parse(settings.get(companyId, SettingKey.BUSINESS_DAY_CUTOFF_TIME)));
            if (assignment.awaitingPaperwork()) {
                periodId = null;
                lateEntry = false;
            } else {
                var bounds = Objects.requireNonNull(assignment.period());
                var periodRow = store.getOrCreatePeriod(
                        companyId,
                        ids.newId(),
                        order.customerId(),
                        order.contractId(),
                        bounds.start(),
                        bounds.end(),
                        now);
                periodId = periodRow.id();
                lateEntry = assignment.lateEntry();
            }
        }

        var assembled = lateEntry ? StatementLineAssembler.assemble(orderInput, tripInputs, true) : preliminary;
        UUID lineId = existingOpt.map(StatementStore.LineRow::id).orElseGet(ids::newId);
        var before = existingOpt.map(StatementStore.LineRow::data).orElse(null);

        store.upsertLine(
                lineId,
                companyId,
                periodId,
                order.customerId(),
                order.contractId(),
                orderId,
                assembled.latestTripId(),
                assembled.data(),
                assembled.flags(),
                now);

        events.publishEvent(new AuditRecord(
                companyId,
                existingOpt.isPresent() ? "STATEMENT_LINE_UPDATED" : "STATEMENT_LINE_CREATED",
                "StatementLine",
                lineId,
                before,
                assembled.data(),
                null,
                null));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    void materializeOrdersOfTrip(UUID companyId, UUID tripId, DomainEvent source) {
        List<UUID> orderIds = store.findOrderIdsByTrip(companyId, tripId);
        for (UUID orderId : orderIds) {
            materializeOrder(companyId, orderId, source);
        }
    }

    private PeriodAssigner.PeriodRule resolveRule(UUID companyId, UUID contractId) {
        if (contractId != null) {
            var found = masterdata.findPeriodRule(companyId, contractId);
            if (found.isPresent()) {
                return PeriodAssigner.PeriodRule.fromContract(found.get());
            }
        }
        return PeriodAssigner.PeriodRule.fromDefaults(
                settings.get(companyId, SettingKey.SETTLEMENT_DEFAULT_PERIOD_TYPE),
                settings.get(companyId, SettingKey.SETTLEMENT_DEFAULT_ASSIGNMENT_RULE));
    }
}
