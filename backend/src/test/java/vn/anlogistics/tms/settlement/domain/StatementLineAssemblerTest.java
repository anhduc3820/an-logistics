package vn.anlogistics.tms.settlement.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.shared.events.dispatch.StopTaskCompleted;
import vn.anlogistics.tms.shared.events.dispatch.TripCompleted;
import vn.anlogistics.tms.shared.events.execution.BillableFactsRecorded;
import vn.anlogistics.tms.shared.events.order.OrderCompleted;

class StatementLineAssemblerTest {

    @Test
    void assemblesLineWithOutsourcedBackfilledEditedAndLateEntryFlagsAndMultiTripOrder() {
        UUID companyId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID pickupPointId = UUID.randomUUID();
        UUID deliveryPointId = UUID.randomUUID();
        UUID pickupLocId = UUID.randomUUID();
        UUID deliveryLocId = UUID.randomUUID();
        UUID trip1Id = UUID.randomUUID();
        UUID trip2Id = UUID.randomUUID();
        UUID stop1Id = UUID.randomUUID();
        UUID stop2Id = UUID.randomUUID();
        UUID proofId = UUID.randomUUID();

        var order = new OrderCompleted(
                UUID.randomUUID(),
                Instant.parse("2026-11-10T10:05:00Z"),
                companyId,
                OrderCompleted.SCHEMA_VERSION,
                orderId,
                "DH-2611-00012",
                "DELIVERY",
                "DONE",
                customerId,
                null,
                "PO-7781",
                null,
                null,
                new BigDecimal("4850"),
                new BigDecimal("18.5"),
                220,
                8,
                false,
                List.of(
                        new OrderCompleted.PointResult(
                                pickupPointId, "PICKUP", 1, 1, pickupLocId, null, null, null, null, "DONE", null),
                        new OrderCompleted.PointResult(
                                deliveryPointId,
                                "DELIVERY",
                                2,
                                2,
                                deliveryLocId,
                                null,
                                null,
                                null,
                                null,
                                "DONE",
                                "CUSTOMER")),
                List.of(),
                true);

        var task1 = new StopTaskCompleted(
                UUID.randomUUID(),
                Instant.parse("2026-11-10T02:00:00Z"),
                companyId,
                StopTaskCompleted.SCHEMA_VERSION,
                trip1Id,
                stop1Id,
                UUID.randomUUID(),
                orderId,
                pickupPointId,
                null,
                "DONE",
                Instant.parse("2026-11-10T01:00:00Z"),
                Instant.parse("2026-11-10T01:20:00Z"),
                Instant.parse("2026-11-10T01:50:00Z"),
                Instant.parse("2026-11-10T02:00:00Z"),
                null,
                List.of(),
                false,
                false,
                null,
                null);

        var task2 = new StopTaskCompleted(
                UUID.randomUUID(),
                Instant.parse("2026-11-10T10:00:00Z"),
                companyId,
                StopTaskCompleted.SCHEMA_VERSION,
                trip2Id,
                stop2Id,
                UUID.randomUUID(),
                orderId,
                deliveryPointId,
                null,
                "DONE",
                Instant.parse("2026-11-10T09:00:00Z"),
                Instant.parse("2026-11-10T09:30:00Z"),
                Instant.parse("2026-11-10T09:55:00Z"),
                Instant.parse("2026-11-10T10:00:00Z"),
                "Người nhận A",
                List.of(new StopTaskCompleted.ProofItem(proofId, "PHOTO", "proofs/c/2026/11/p.jpg")),
                true,
                true,
                12,
                10);

        var trip1 = new TripCompleted(
                UUID.randomUUID(),
                Instant.parse("2026-11-10T03:00:00Z"),
                companyId,
                TripCompleted.SCHEMA_VERSION,
                trip1Id,
                "CX-2611-00001",
                "OWN",
                UUID.randomUUID(),
                "51C-000.01",
                null,
                null,
                null,
                null,
                null,
                UUID.randomUUID(),
                Instant.parse("2026-11-10T00:30:00Z"),
                Instant.parse("2026-11-10T03:00:00Z"),
                new BigDecimal("1000"),
                new BigDecimal("1050"),
                false,
                false,
                List.of(new TripCompleted.Stop(
                        stop1Id,
                        Instant.parse("2026-11-10T01:00:00Z"),
                        Instant.parse("2026-11-10T02:00:00Z"),
                        true,
                        new BigDecimal("4850"))));

        var trip2 = new TripCompleted(
                UUID.randomUUID(),
                Instant.parse("2026-11-10T10:10:00Z"),
                companyId,
                TripCompleted.SCHEMA_VERSION,
                trip2Id,
                "CX-2611-00002",
                "OUTSOURCED",
                null,
                null,
                null,
                null,
                null,
                UUID.randomUUID(),
                "51D-999.88",
                null,
                Instant.parse("2026-11-10T04:00:00Z"),
                Instant.parse("2026-11-10T10:10:00Z"),
                null,
                null,
                true,
                true,
                List.of(new TripCompleted.Stop(
                        stop2Id,
                        Instant.parse("2026-11-10T09:00:00Z"),
                        Instant.parse("2026-11-10T10:00:00Z"),
                        false,
                        BigDecimal.ZERO)));

        var facts2 = List.of(
                new BillableFactsRecorded.Fact(
                        null, null, "TOTAL_KM", new BigDecimal("78.5"), null, List.of("odometer_from_device")),
                new BillableFactsRecorded.Fact(null, null, "LOADED_KM", new BigDecimal("60.0"), null, List.of()),
                new BillableFactsRecorded.Fact(null, null, "EMPTY_KM", new BigDecimal("18.5"), null, List.of()),
                new BillableFactsRecorded.Fact(null, null, "OVERNIGHT_COUNT", BigDecimal.ONE, null, List.of()),
                new BillableFactsRecorded.Fact(null, stop2Id, "WAIT_MIN", new BigDecimal("30"), null, List.of()),
                new BillableFactsRecorded.Fact(null, stop2Id, "HANDLING_MIN", new BigDecimal("25"), null, List.of()),
                new BillableFactsRecorded.Fact(null, stop2Id, "HANDLED_BY", null, "DRIVER", List.of()),
                new BillableFactsRecorded.Fact(orderId, null, "STOP_COUNT", new BigDecimal("2"), null, List.of()),
                // đơn khác đi chung chuyến 2, điểm của nó thiếu người bốc xếp
                new BillableFactsRecorded.Fact(UUID.randomUUID(), null, "STOP_COUNT", BigDecimal.ONE, null, List.of()),
                new BillableFactsRecorded.Fact(
                        null, UUID.randomUUID(), "HANDLING_MIN", BigDecimal.TEN, null, List.of("handled_by_missing")));

        var assembled = StatementLineAssembler.assemble(
                new StatementLineAssembler.OrderSnapshotInput(
                        order,
                        null,
                        null,
                        List.of(task1, task2),
                        "RECEIVED_BY_OFFICE",
                        Instant.parse("2026-11-12T02:00:00Z"),
                        Map.of(pickupLocId, "Kho Long Hậu", deliveryLocId, "Đại lý Bình Dương")),
                List.of(
                        new StatementLineAssembler.TripSnapshotInput(
                                trip1Id,
                                trip1,
                                1,
                                List.of(new BillableFactsRecorded.Fact(
                                        null, null, "TOTAL_KM", new BigDecimal("50.0"), null, List.of())),
                                false,
                                "Thùng kín 5 tấn"),
                        new StatementLineAssembler.TripSnapshotInput(trip2Id, trip2, 2, facts2, true, "Xe thuê ngoài")),
                true);

        // Đ-43f: trip_id trên dòng là chuyến cuối; data.trips giữ đủ danh sách chuyến
        assertThat(assembled.latestTripId()).isEqualTo(trip2Id);
        assertThat(assembled.data().trips()).hasSize(2);
        // TC-412-U1: chuyến 2 chở hai đơn; chuyến 1 chưa có dữ kiện của đơn nào
        assertThat(assembled.data().trips())
                .extracting(StatementLineData.TripSummary::orderCount)
                .containsExactly(null, 2);
        assertThat(assembled.data().factFlags()).doesNotContain("handled_by_missing");
        assertThat(assembled.data().outsourced()).isTrue();
        assertThat(assembled.data().vehiclePlate()).isEqualTo("51D-999.88");
        assertThat(assembled.data().totalKm()).isEqualByComparingTo("128.5");
        assertThat(assembled.data().pickupPlaces()).containsExactly("Kho Long Hậu");
        assertThat(assembled.data().deliveryPlaces()).containsExactly("Đại lý Bình Dương");
        assertThat(assembled.data().redeliveryCustomer()).isEqualTo(1);
        assertThat(assembled.data().stops()).hasSize(2);
        assertThat(assembled.data().stops().get(1).waitMin()).isEqualTo(30);
        assertThat(assembled.data().stops().get(1).proofs()).hasSize(1);
        assertThat(assembled.data().stops().get(1).palletsDelivered()).isEqualTo(12);
        assertThat(assembled.data().stops().get(1).palletsReturned()).isEqualTo(10);
        assertThat(assembled.data().stops().get(0).palletsDelivered()).isNull();
        assertThat(assembled.flags())
                .containsExactlyInAnyOrder(LineFlags.EDITED, LineFlags.BACKFILLED, LineFlags.LATE_ENTRY);
        assertThat(assembled.assignmentDates().lastDeliveryDoneAt()).isEqualTo(Instant.parse("2026-11-10T09:55:00Z"));
        assertThat(assembled.assignmentDates().firstPickupDoneAt()).isEqualTo(Instant.parse("2026-11-10T01:50:00Z"));
    }

    @Test
    void earlyCancelledOrderDoesNotMaterializeUnlessLateCancelOrExistingLine() {
        var earlyCancelled = new OrderCompleted(
                UUID.randomUUID(),
                Instant.parse("2026-11-10T10:00:00Z"),
                UUID.randomUUID(),
                OrderCompleted.SCHEMA_VERSION,
                UUID.randomUUID(),
                "DH-2611-00099",
                "DELIVERY",
                "CANCELLED",
                UUID.randomUUID(),
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                false,
                List.of(),
                List.of(),
                true);

        assertThat(StatementLineAssembler.shouldMaterialize(earlyCancelled, null, false))
                .isFalse();
        assertThat(StatementLineAssembler.shouldMaterialize(earlyCancelled, true, false))
                .isTrue();
        assertThat(StatementLineAssembler.shouldMaterialize(earlyCancelled, false, true))
                .isTrue();
    }

    @Test
    void BR23_orderWithoutPaperworkDoesNotWaitForIt() {
        var none = assembleSimple("PO-1", false, "2026-11-10T03:00:00Z");
        var required = assembleSimple("PO-1", true, "2026-11-10T03:00:00Z");

        assertThat(none.data().paperworkStatus()).isEqualTo("NOT_REQUIRED");
        assertThat(none.assignmentDates().paperworkNotRequired()).isTrue();
        assertThat(required.assignmentDates().paperworkNotRequired()).isFalse();
    }

    @Test
    void BR25_diffShowsReferenceAndStopTimeChanges() {
        var before = assembleSimple("PO-1", true, "2026-11-10T03:00:00Z").data();
        var after = assembleSimple("PO-2", true, "2026-11-10T04:00:00Z").data();

        var diff = VersionDiff.compare(
                1,
                List.of(new StatementVersionLine(before.orderId(), null, List.of(), before)),
                2,
                List.of(new StatementVersionLine(before.orderId(), null, List.of(), after)));

        var changes = diff.diffs().getFirst().changes();
        assertThat(changes).extracting(VersionDiff.FieldChange::field).contains("customerRef", "stops");
        assertThat(changes)
                .filteredOn(c -> c.field().equals("stops"))
                .allSatisfy(c -> assertThat(c.before()).isNotEqualTo(c.after()));
    }

    /** Đ-63 (DEC-08): lần lấy hàng thất bại vẫn hiện trong chi tiết nhưng không phải lúc đã lấy hàng (BR-23). */
    @Test
    void DEC08_failedPickupIsShownButDoesNotSetTheFirstPickupTime() {
        UUID first = new UUID(0, 11);
        UUID second = new UUID(0, 12);
        UUID delivery = new UUID(0, 13);
        var order = new OrderCompleted(
                UUID.randomUUID(),
                Instant.parse("2026-12-02T10:00:00Z"),
                new UUID(0, 1),
                OrderCompleted.SCHEMA_VERSION,
                new UUID(0, 2),
                "DH-1",
                "DELIVERY",
                "DONE",
                new UUID(0, 4),
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                false,
                List.of(
                        point(first, "PICKUP", 1, 1, "FAILED"),
                        point(second, "PICKUP", 1, 2, "DONE"),
                        point(delivery, "DELIVERY", 2, 1, "DONE")),
                List.of(),
                false);

        var line = StatementLineAssembler.assemble(
                new StatementLineAssembler.OrderSnapshotInput(
                        order,
                        null,
                        false,
                        List.of(
                                task(first, "FAILED", "2026-11-30T03:00:00Z"),
                                task(second, "DONE", "2026-12-01T03:00:00Z"),
                                task(delivery, "DONE", "2026-12-02T03:00:00Z")),
                        null,
                        null,
                        java.util.Map.of()),
                List.of(),
                false);

        assertThat(line.assignmentDates().firstPickupDoneAt()).isEqualTo(Instant.parse("2026-12-01T03:00:00Z"));
        assertThat(line.data().stops()).hasSize(3);
        assertThat(line.data().stops().getFirst().result()).isEqualTo("FAILED");
        assertThat(line.data().stops().getFirst().completedAt()).isEqualTo(Instant.parse("2026-11-30T03:00:00Z"));
    }

    private static OrderCompleted.PointResult point(UUID id, String type, int seq, int attempt, String result) {
        return new OrderCompleted.PointResult(id, type, seq, attempt, null, null, "Kho A", null, null, result, null);
    }

    private static StopTaskCompleted task(UUID pointId, String status, String completedAt) {
        return new StopTaskCompleted(
                UUID.randomUUID(),
                Instant.parse(completedAt),
                new UUID(0, 1),
                StopTaskCompleted.SCHEMA_VERSION,
                new UUID(0, 5),
                UUID.randomUUID(),
                UUID.randomUUID(),
                new UUID(0, 2),
                pointId,
                null,
                status,
                null,
                null,
                Instant.parse(completedAt),
                null,
                null,
                List.of(),
                false,
                false,
                null,
                null);
    }

    private static StatementLineAssembler.AssembledLine assembleSimple(
            String customerRef, boolean paperworkRequired, String deliveredAt) {
        UUID companyId = new UUID(0, 1);
        UUID orderId = new UUID(0, 2);
        UUID pointId = new UUID(0, 3);
        var order = new OrderCompleted(
                UUID.randomUUID(),
                Instant.parse("2026-11-10T10:00:00Z"),
                companyId,
                OrderCompleted.SCHEMA_VERSION,
                orderId,
                "DH-1",
                "DELIVERY",
                "DONE",
                new UUID(0, 4),
                null,
                customerRef,
                null,
                null,
                null,
                null,
                null,
                null,
                false,
                List.of(new OrderCompleted.PointResult(
                        pointId, "DELIVERY", 1, 1, null, null, "Kho A", null, null, "DONE", null)),
                List.of(),
                paperworkRequired);
        var task = new StopTaskCompleted(
                UUID.randomUUID(),
                Instant.parse(deliveredAt),
                companyId,
                StopTaskCompleted.SCHEMA_VERSION,
                new UUID(0, 5),
                new UUID(0, 6),
                new UUID(0, 7),
                orderId,
                pointId,
                null,
                "DONE",
                null,
                null,
                Instant.parse(deliveredAt),
                null,
                null,
                List.of(),
                false,
                false,
                null,
                null);
        return StatementLineAssembler.assemble(
                new StatementLineAssembler.OrderSnapshotInput(
                        order, null, false, List.of(task), null, null, java.util.Map.of()),
                List.of(),
                false);
    }
}
