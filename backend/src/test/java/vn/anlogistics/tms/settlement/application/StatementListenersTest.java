package vn.anlogistics.tms.settlement.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import vn.anlogistics.tms.masterdata.MasterdataApi;
import vn.anlogistics.tms.masterdata.domain.PeriodCalculator;
import vn.anlogistics.tms.masterdata.domain.PeriodType;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.settlement.domain.LineFlags;
import vn.anlogistics.tms.settlement.domain.SettlementPeriodStatus;
import vn.anlogistics.tms.settlement.infrastructure.PeriodReadinessStore;
import vn.anlogistics.tms.settlement.infrastructure.StatementStore;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.dispatch.CorrectionApplied;
import vn.anlogistics.tms.shared.events.dispatch.StopTaskCompleted;
import vn.anlogistics.tms.shared.events.dispatch.TripCompleted;
import vn.anlogistics.tms.shared.events.documents.PaperworkStatusChanged;
import vn.anlogistics.tms.shared.events.execution.BillableFactsRecorded;
import vn.anlogistics.tms.shared.events.order.OrderCompleted;

class StatementListenersTest {

    private final Clock clock = Clock.fixed(Instant.parse("2026-11-15T10:00:00Z"), ZoneOffset.UTC);
    private final Set<String> processed = new HashSet<>();
    private final ProcessedEventRegistry registry = (listener, eventId) -> processed.add(listener + ":" + eventId);

    private StatementStore store;
    private MasterdataApi masterdata;
    private SettingsApi settings;
    private IdGenerator ids;
    private ApplicationEventPublisher publisher;
    private PeriodDiscrepancyRecorder discrepancies;
    private OrderLineListener orderListener;
    private TripLineListener tripListener;
    private FactsListener factsListener;
    private PaperworkStatusListener paperworkListener;

    private final Map<UUID, StatementStore.OrderSnapshotRow> orderSnapshots = new HashMap<>();
    private final Map<UUID, StatementStore.TripSnapshotRow> tripSnapshots = new HashMap<>();
    private final Map<UUID, StatementStore.LineRow> linesByOrder = new HashMap<>();
    private final Map<UUID, StatementStore.PeriodRow> periodsById = new HashMap<>();

    @BeforeEach
    void setUp() {
        store = mock(StatementStore.class);
        masterdata = mock(MasterdataApi.class);
        settings = mock(SettingsApi.class);
        ids = UUID::randomUUID;
        publisher = mock(ApplicationEventPublisher.class);
        discrepancies = mock(PeriodDiscrepancyRecorder.class);

        when(settings.get(any(), eq(SettingKey.SETTLEMENT_DEFAULT_PERIOD_TYPE))).thenReturn("MONTH");
        when(settings.get(any(), eq(SettingKey.BUSINESS_DAY_CUTOFF_TIME))).thenReturn("04:00");
        when(settings.get(any(), eq(SettingKey.SETTLEMENT_DEFAULT_ASSIGNMENT_RULE)))
                .thenReturn("LAST_DELIVERY_DONE");
        when(masterdata.calculatePeriod(any(), any(), any(Integer.class))).thenAnswer(inv -> {
            var b = PeriodCalculator.periodContaining(
                    inv.getArgument(0), PeriodType.parse(inv.getArgument(1)), inv.getArgument(2));
            return new MasterdataApi.PeriodBounds(b.start(), b.end());
        });

        org.mockito.Mockito.doAnswer(inv -> {
                    OrderCompleted ev = inv.getArgument(0);
                    var prev = orderSnapshots.get(ev.orderId());
                    orderSnapshots.put(
                            ev.orderId(),
                            new StatementStore.OrderSnapshotRow(
                                    ev.orderId(),
                                    ev.companyId(),
                                    ev,
                                    prev == null ? null : prev.cancelReasonCode(),
                                    prev == null ? null : prev.lateCancel(),
                                    prev == null ? List.of() : prev.stopTasks(),
                                    prev == null ? null : prev.paperworkStatus(),
                                    prev == null ? null : prev.paperworkReceivedAt(),
                                    prev == null ? List.of() : prev.tripIds()));
                    return null;
                })
                .when(store)
                .saveOrderCompleted(any(), any());

        org.mockito.Mockito.doAnswer(inv -> {
                    StopTaskCompleted ev = inv.getArgument(0);
                    var prev = orderSnapshots.get(ev.orderId());
                    var tasks = new java.util.ArrayList<StopTaskCompleted>();
                    var trips = new java.util.LinkedHashSet<UUID>();
                    if (prev != null) {
                        prev.stopTasks().stream()
                                .filter(t -> !t.stopTaskId().equals(ev.stopTaskId()))
                                .forEach(tasks::add);
                        trips.addAll(prev.tripIds());
                    }
                    tasks.add(ev);
                    trips.add(ev.tripId());
                    orderSnapshots.put(
                            ev.orderId(),
                            new StatementStore.OrderSnapshotRow(
                                    ev.orderId(),
                                    ev.companyId(),
                                    prev == null ? null : prev.order(),
                                    prev == null ? null : prev.cancelReasonCode(),
                                    prev == null ? null : prev.lateCancel(),
                                    tasks,
                                    prev == null ? null : prev.paperworkStatus(),
                                    prev == null ? null : prev.paperworkReceivedAt(),
                                    List.copyOf(trips)));
                    return null;
                })
                .when(store)
                .addStopTaskCompleted(any(), any());

        org.mockito.Mockito.doAnswer(inv -> {
                    UUID companyId = inv.getArgument(0);
                    UUID orderId = inv.getArgument(1);
                    UUID tripId = inv.getArgument(2);
                    var prev = orderSnapshots.get(orderId);
                    var trips = new java.util.LinkedHashSet<UUID>();
                    if (prev != null) {
                        trips.addAll(prev.tripIds());
                    }
                    trips.add(tripId);
                    orderSnapshots.put(
                            orderId,
                            new StatementStore.OrderSnapshotRow(
                                    orderId,
                                    companyId,
                                    prev == null ? null : prev.order(),
                                    prev == null ? null : prev.cancelReasonCode(),
                                    prev == null ? null : prev.lateCancel(),
                                    prev == null ? List.of() : prev.stopTasks(),
                                    prev == null ? null : prev.paperworkStatus(),
                                    prev == null ? null : prev.paperworkReceivedAt(),
                                    List.copyOf(trips)));
                    return null;
                })
                .when(store)
                .linkOrderToTrip(any(), any(), any(), any());

        org.mockito.Mockito.doAnswer(inv -> {
                    TripCompleted ev = inv.getArgument(0);
                    var prev = tripSnapshots.get(ev.tripId());
                    tripSnapshots.put(
                            ev.tripId(),
                            new StatementStore.TripSnapshotRow(
                                    ev.tripId(),
                                    ev.companyId(),
                                    ev,
                                    prev == null ? 0 : prev.factsRevision(),
                                    prev == null ? List.of() : prev.facts(),
                                    prev != null && prev.edited()));
                    return null;
                })
                .when(store)
                .saveTripCompleted(any(), any());

        org.mockito.Mockito.doAnswer(inv -> {
                    UUID companyId = inv.getArgument(0);
                    UUID tripId = inv.getArgument(1);
                    var prev = tripSnapshots.get(tripId);
                    tripSnapshots.put(
                            tripId,
                            new StatementStore.TripSnapshotRow(
                                    tripId,
                                    companyId,
                                    prev == null ? null : prev.trip(),
                                    prev == null ? 0 : prev.factsRevision(),
                                    prev == null ? List.of() : prev.facts(),
                                    true));
                    return null;
                })
                .when(store)
                .markTripEdited(any(), any(), any());

        when(store.saveBillableFactsIfNewer(any(), any())).thenAnswer(inv -> {
            BillableFactsRecorded ev = inv.getArgument(0);
            var prev = tripSnapshots.get(ev.tripId());
            if (prev != null && ev.revision() <= prev.factsRevision()) {
                return false;
            }
            tripSnapshots.put(
                    ev.tripId(),
                    new StatementStore.TripSnapshotRow(
                            ev.tripId(),
                            ev.companyId(),
                            prev == null ? null : prev.trip(),
                            ev.revision(),
                            ev.facts(),
                            prev != null && prev.edited()));
            return true;
        });

        org.mockito.Mockito.doAnswer(inv -> {
                    UUID companyId = inv.getArgument(0);
                    UUID orderId = inv.getArgument(1);
                    String status = inv.getArgument(2);
                    Instant at = inv.getArgument(3);
                    var prev = orderSnapshots.get(orderId);
                    Instant received = prev != null && prev.paperworkReceivedAt() != null
                            ? prev.paperworkReceivedAt()
                            : ("RECEIVED_BY_OFFICE".equals(status) ? at : null);
                    orderSnapshots.put(
                            orderId,
                            new StatementStore.OrderSnapshotRow(
                                    orderId,
                                    companyId,
                                    prev == null ? null : prev.order(),
                                    prev == null ? null : prev.cancelReasonCode(),
                                    prev == null ? null : prev.lateCancel(),
                                    prev == null ? List.of() : prev.stopTasks(),
                                    status,
                                    received,
                                    prev == null ? List.of() : prev.tripIds()));
                    return null;
                })
                .when(store)
                .savePaperworkStatus(any(), any(), any(), any(), any());

        when(store.findOrderSnapshot(any(), any()))
                .thenAnswer(inv -> Optional.ofNullable(orderSnapshots.get(inv.getArgument(1))));
        when(store.findTripSnapshots(any(), any())).thenAnswer(inv -> {
            List<UUID> tripIds = inv.getArgument(1);
            return tripIds.stream()
                    .map(tripSnapshots::get)
                    .filter(java.util.Objects::nonNull)
                    .toList();
        });
        when(store.findOrderIdsByTrip(any(), any())).thenAnswer(inv -> {
            UUID tripId = inv.getArgument(1);
            return orderSnapshots.values().stream()
                    .filter(s -> s.tripIds().contains(tripId))
                    .map(StatementStore.OrderSnapshotRow::orderId)
                    .toList();
        });
        when(store.findLineByOrder(any(), any()))
                .thenAnswer(inv -> Optional.ofNullable(linesByOrder.get(inv.getArgument(1))));
        when(store.findPeriodById(any(), any()))
                .thenAnswer(inv -> Optional.ofNullable(periodsById.get(inv.getArgument(1))));
        when(store.findPeriod(any(), any(), any(), any())).thenAnswer(inv -> {
            UUID customerId = inv.getArgument(1);
            UUID contractId = inv.getArgument(2);
            LocalDate start = inv.getArgument(3);
            return periodsById.values().stream()
                    .filter(p -> p.customerId().equals(customerId)
                            && java.util.Objects.equals(p.contractId(), contractId)
                            && p.periodStart().equals(start))
                    .findFirst();
        });
        when(store.getOrCreatePeriod(any(), any(), any(), any(), any(), any(), any()))
                .thenAnswer(inv -> {
                    UUID companyId = inv.getArgument(0);
                    UUID newId = inv.getArgument(1);
                    UUID customerId = inv.getArgument(2);
                    UUID contractId = inv.getArgument(3);
                    LocalDate start = inv.getArgument(4);
                    LocalDate end = inv.getArgument(5);
                    var existing = periodsById.values().stream()
                            .filter(p -> p.customerId().equals(customerId)
                                    && java.util.Objects.equals(p.contractId(), contractId)
                                    && p.periodStart().equals(start))
                            .findFirst();
                    if (existing.isPresent()) {
                        return existing.get();
                    }
                    var created = new StatementStore.PeriodRow(
                            newId,
                            companyId,
                            customerId,
                            contractId,
                            start,
                            end,
                            SettlementPeriodStatus.OPEN,
                            0,
                            null,
                            null,
                            null,
                            0,
                            0L);
                    periodsById.put(newId, created);
                    return created;
                });
        org.mockito.Mockito.doAnswer(inv -> {
                    var row = new StatementStore.LineRow(
                            inv.getArgument(0),
                            inv.getArgument(1),
                            inv.getArgument(2),
                            inv.getArgument(3),
                            inv.getArgument(4),
                            inv.getArgument(5),
                            inv.getArgument(6),
                            inv.getArgument(7),
                            inv.getArgument(8),
                            inv.getArgument(9),
                            0L);
                    linesByOrder.put(row.orderId(), row);
                    return null;
                })
                .when(store)
                .upsertLine(any(), any(), any(), any(), any(), any(), any(), any(), any(), any());

        var materializer =
                new SettlementLineMaterializer(store, masterdata, settings, ids, clock, publisher, discrepancies);
        orderListener = new OrderLineListener(registry, store, materializer, clock);
        tripListener = new TripLineListener(registry, store, mock(PeriodReadinessStore.class), materializer, clock);
        factsListener = new FactsListener(registry, store, materializer, clock);
        paperworkListener = new PaperworkStatusListener(registry, store, materializer, clock);
    }

    @Test
    void replayOrderCompletedDoesNotDuplicateLineAndFactsBeforeOrderAreMergedAndOlderRevisionIgnored() {
        UUID companyId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        UUID tripId = UUID.randomUUID();
        UUID stopId = UUID.randomUUID();
        UUID pointId = UUID.randomUUID();

        // 1. BillableFactsRecorded (rev=2), TripCompleted và StopTaskCompleted đến TRƯỚC OrderCompleted
        factsListener.on(new BillableFactsRecorded(
                UUID.randomUUID(),
                Instant.parse("2026-11-10T10:00:00Z"),
                companyId,
                tripId,
                2,
                List.of(
                        new BillableFactsRecorded.Fact(
                                null, null, "TOTAL_KM", new BigDecimal("120.5"), null, List.of()),
                        new BillableFactsRecorded.Fact(
                                orderId, null, "STOP_COUNT", new BigDecimal("2"), null, List.of()))));

        tripListener.on(new TripCompleted(
                UUID.randomUUID(),
                Instant.parse("2026-11-10T10:00:00Z"),
                companyId,
                TripCompleted.SCHEMA_VERSION,
                tripId,
                "CX-2611-00010",
                "OWN",
                UUID.randomUUID(),
                "51C-123.45",
                null,
                null,
                null,
                null,
                null,
                null,
                Instant.parse("2026-11-10T06:00:00Z"),
                Instant.parse("2026-11-10T10:00:00Z"),
                new BigDecimal("100"),
                new BigDecimal("220.5"),
                false,
                false,
                List.of()));

        tripListener.on(new StopTaskCompleted(
                UUID.randomUUID(),
                Instant.parse("2026-11-10T09:50:00Z"),
                companyId,
                StopTaskCompleted.SCHEMA_VERSION,
                tripId,
                stopId,
                UUID.randomUUID(),
                orderId,
                pointId,
                null,
                "DONE",
                Instant.parse("2026-11-10T09:00:00Z"),
                Instant.parse("2026-11-10T09:15:00Z"),
                Instant.parse("2026-11-10T09:45:00Z"),
                Instant.parse("2026-11-10T09:50:00Z"),
                "Anh Minh",
                List.of(),
                false,
                true,
                null,
                null));

        assertThat(linesByOrder).isEmpty();

        // 2. OrderCompleted đến sau -> ghép đủ dữ liệu chuyến, dữ kiện và cờ backfilled
        var orderCompleted = new OrderCompleted(
                UUID.randomUUID(),
                Instant.parse("2026-11-10T10:01:00Z"),
                companyId,
                OrderCompleted.SCHEMA_VERSION,
                orderId,
                "DH-2611-00010",
                "DELIVERY",
                "DONE",
                customerId,
                null,
                "REF-10",
                null,
                null,
                new BigDecimal("2500"),
                null,
                50,
                2,
                false,
                List.of(new OrderCompleted.PointResult(
                        pointId, "DELIVERY", 1, 1, null, null, "Kho Quận 7", null, null, "DONE", null)),
                List.of(),
                true);

        orderListener.on(orderCompleted);
        // Phát lại cùng eventId không ghi lần hai
        orderListener.on(orderCompleted);
        verify(store, times(1)).upsertLine(any(), any(), any(), any(), any(), any(), any(), any(), any(), any());

        var line = linesByOrder.get(orderId);
        assertThat(line).isNotNull();
        assertThat(line.flags()).containsExactly(LineFlags.BACKFILLED);
        assertThat(line.data().totalKm()).isEqualByComparingTo("120.5");
        assertThat(line.data().vehiclePlate()).isEqualTo("51C-123.45");
        assertThat(line.data().tripCode()).isEqualTo("CX-2611-00010");

        // 3. BillableFactsRecorded với revision cũ hơn (rev=1) hoặc bằng (rev=2) bị bỏ qua
        factsListener.on(new BillableFactsRecorded(
                UUID.randomUUID(),
                Instant.parse("2026-11-10T10:05:00Z"),
                companyId,
                tripId,
                1,
                List.of(new BillableFactsRecorded.Fact(
                        null, null, "TOTAL_KM", new BigDecimal("999.0"), null, List.of()))));
        assertThat(linesByOrder.get(orderId).data().totalKm()).isEqualByComparingTo("120.5");

        // 4. Revision mới hơn (rev=3) cập nhật dòng
        factsListener.on(new BillableFactsRecorded(
                UUID.randomUUID(),
                Instant.parse("2026-11-10T10:06:00Z"),
                companyId,
                tripId,
                3,
                List.of(
                        new BillableFactsRecorded.Fact(
                                null, null, "TOTAL_KM", new BigDecimal("135.0"), null, List.of()),
                        new BillableFactsRecorded.Fact(
                                orderId, null, "STOP_COUNT", new BigDecimal("2"), null, List.of()))));
        // 5. CorrectionApplied gắn cờ edited trên dòng bảng kê (BR-22)
        var correctionApplied = new CorrectionApplied(
                UUID.randomUUID(),
                Instant.parse("2026-11-10T10:07:00Z"),
                companyId,
                UUID.randomUUID(),
                tripId,
                null,
                "ODOMETER_END",
                "220.5",
                "235.0");
        tripListener.on(correctionApplied);
        tripListener.on(correctionApplied);
        assertThat(linesByOrder.get(orderId).flags()).contains(LineFlags.EDITED, LineFlags.BACKFILLED);
    }

    @Test
    void lateEventForClosedPeriodDoesNotMutateExistingLine_andPaperworkReceivedAssignsPeriod() {
        UUID companyId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID contractId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();

        when(masterdata.findPeriodRule(companyId, contractId))
                .thenReturn(Optional.of(new MasterdataApi.ContractPeriodRule(
                        contractId, customerId, "MONTH", (short) 1, "PAPERWORK_RECEIVED", "STANDARD")));

        orderListener.on(new OrderCompleted(
                UUID.randomUUID(),
                Instant.parse("2026-11-20T08:00:00Z"),
                companyId,
                OrderCompleted.SCHEMA_VERSION,
                orderId,
                "DH-2611-00020",
                "DELIVERY",
                "DONE",
                customerId,
                contractId,
                null,
                null,
                null,
                new BigDecimal("1000"),
                null,
                10,
                null,
                false,
                List.of(),
                List.of(),
                true));

        // Chưa nhận chứng từ -> period_id để trống (Đ-43 Q2)
        assertThat(linesByOrder.get(orderId).periodId()).isNull();

        // Nhận chứng từ -> xếp vào kỳ tháng 11
        paperworkListener.on(new PaperworkStatusChanged(
                UUID.randomUUID(),
                Instant.parse("2026-11-25T04:00:00Z"),
                companyId,
                orderId,
                customerId,
                "RECEIVED_BY_OFFICE",
                null));
        UUID assignedPeriodId = linesByOrder.get(orderId).periodId();
        assertThat(assignedPeriodId).isNotNull();

        // Khi kỳ đã chốt (CLOSED), sự kiện muộn không được sửa dòng đã chốt (Đ-43g)
        var openPeriod = periodsById.get(assignedPeriodId);
        periodsById.put(
                assignedPeriodId,
                new StatementStore.PeriodRow(
                        openPeriod.id(),
                        openPeriod.companyId(),
                        openPeriod.customerId(),
                        openPeriod.contractId(),
                        openPeriod.periodStart(),
                        openPeriod.periodEnd(),
                        SettlementPeriodStatus.CLOSED,
                        1,
                        null,
                        null,
                        null,
                        1,
                        1L));

        org.mockito.Mockito.clearInvocations(store);
        paperworkListener.on(new PaperworkStatusChanged(
                UUID.randomUUID(),
                Instant.parse("2026-11-29T04:00:00Z"),
                companyId,
                orderId,
                customerId,
                "RETURNED_TO_CUSTOMER",
                null));
        verify(store, never()).upsertLine(any(), any(), any(), any(), any(), any(), any(), any(), any(), any());
    }
}
