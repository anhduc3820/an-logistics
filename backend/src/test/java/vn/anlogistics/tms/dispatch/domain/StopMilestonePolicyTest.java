package vn.anlogistics.tms.dispatch.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StopMilestonePolicyTest {

    private static final Instant T1 = Instant.parse("2026-12-09T01:00:00Z");
    private static final Instant T2 = Instant.parse("2026-12-09T01:10:00Z");
    private static final Instant T3 = Instant.parse("2026-12-09T01:25:00Z");
    private static final Instant T4 = Instant.parse("2026-12-09T01:40:00Z");

    @Test
    void BR14_startRequiresOdometerAndPhoto() {
        assertThat(StopMilestonePolicy.validateStartInput(null, "proofs/x.jpg")).isEqualTo("ODOMETER_REQUIRED");
        assertThat(StopMilestonePolicy.validateStartInput(new BigDecimal("-1.0"), "proofs/x.jpg"))
                .isEqualTo("ODOMETER_INVALID");
        assertThat(StopMilestonePolicy.validateStartInput(new BigDecimal("12345.67"), "proofs/x.jpg"))
                .isEqualTo("ODOMETER_INVALID");
        assertThat(StopMilestonePolicy.validateStartInput(new BigDecimal("12345.6"), null))
                .isEqualTo("ODOMETER_PHOTO_REQUIRED");
        assertThat(StopMilestonePolicy.validateStartInput(new BigDecimal("12345.6"), "  "))
                .isEqualTo("ODOMETER_PHOTO_REQUIRED");
    }

    @Test
    void BR14_allowsValidStartOdometerAndPhoto() {
        assertThat(StopMilestonePolicy.validateStartInput(new BigDecimal("12345.6"), "proofs/x.jpg"))
                .isNull();
        assertThat(StopMilestonePolicy.validateStartInput(BigDecimal.ZERO, "proofs/x.jpg"))
                .isNull();
    }

    @Test
    void BR11_appliesMilestonesInOrderWithoutFlag() {
        var initial = StopMilestonePolicy.StopSnapshot.initial(StopStatus.EN_ROUTE);

        var arrived = StopMilestonePolicy.onArrive(TripStatus.IN_PROGRESS, true, initial, T1, false);
        assertThat(arrived).isInstanceOf(StopMilestonePolicy.MilestoneDecision.Apply.class);
        var s1 = ((StopMilestonePolicy.MilestoneDecision.Apply) arrived);
        assertThat(s1.outOfOrder()).isFalse();
        assertThat(s1.updated().status()).isEqualTo(StopStatus.ARRIVED);
        assertThat(s1.updated().arrivedAt()).isEqualTo(T1);

        var working =
                StopMilestonePolicy.onWorkStart(TripStatus.IN_PROGRESS, true, s1.updated(), HandledBy.WAREHOUSE, T2);
        var s2 = ((StopMilestonePolicy.MilestoneDecision.Apply) working);
        assertThat(s2.outOfOrder()).isFalse();
        assertThat(s2.updated().status()).isEqualTo(StopStatus.IN_SERVICE);
        assertThat(s2.updated().workStartedAt()).isEqualTo(T2);
        assertThat(s2.updated().handledBy()).isEqualTo(HandledBy.WAREHOUSE);

        // Giả sử việc tại điểm đã xong -> điểm sang DONE
        var doneSnap = s2.updated().withStatusAndDoneAt(StopStatus.DONE, T3);

        var departed = StopMilestonePolicy.onDepart(TripStatus.IN_PROGRESS, true, doneSnap, T4);
        var s3 = ((StopMilestonePolicy.MilestoneDecision.Apply) departed);
        assertThat(s3.outOfOrder()).isFalse();
        assertThat(s3.updated().status()).isEqualTo(StopStatus.DONE);
        assertThat(s3.updated().departedAt()).isEqualTo(T4);
    }

    @Test
    void BR11_flagsOutOfOrder() {
        // WORK_STARTED đến khi điểm còn PENDING (chưa nhận ARRIVED) -> vẫn ghi mốc, tiến lên IN_SERVICE, gắn cờ
        // out_of_order
        var pending = StopMilestonePolicy.StopSnapshot.initial(StopStatus.PENDING);
        var jumped = StopMilestonePolicy.onWorkStart(TripStatus.IN_PROGRESS, true, pending, HandledBy.DRIVER, T2);
        var appliedJump = (StopMilestonePolicy.MilestoneDecision.Apply) jumped;
        assertThat(appliedJump.outOfOrder()).isTrue();
        assertThat(appliedJump.updated().status()).isEqualTo(StopStatus.IN_SERVICE);
        assertThat(appliedJump.updated().workStartedAt()).isEqualTo(T2);
        assertThat(appliedJump.updated().arrivedAt()).isNull();

        // ARRIVED đến muộn sau WORK_STARTED -> ghi bổ sung arrived_at, KHÔNG lùi trạng thái về ARRIVED, gắn cờ
        // out_of_order
        var lateArrive = StopMilestonePolicy.onArrive(TripStatus.IN_PROGRESS, true, appliedJump.updated(), T1, true);
        var appliedLate = (StopMilestonePolicy.MilestoneDecision.Apply) lateArrive;
        assertThat(appliedLate.outOfOrder()).isTrue();
        assertThat(appliedLate.updated().status()).isEqualTo(StopStatus.IN_SERVICE);
        assertThat(appliedLate.updated().arrivedAt()).isEqualTo(T1);
        assertThat(appliedLate.updated().geofenceMismatch()).isTrue();

        // DEPARTED đến trước khi các việc xong -> vẫn ghi departed_at, gắn cờ out_of_order
        var earlyDepart = StopMilestonePolicy.onDepart(TripStatus.IN_PROGRESS, true, appliedLate.updated(), T4);
        var appliedDepart = (StopMilestonePolicy.MilestoneDecision.Apply) earlyDepart;
        assertThat(appliedDepart.outOfOrder()).isTrue();
        assertThat(appliedDepart.updated().departedAt()).isEqualTo(T4);
    }

    @Test
    void BR11_skipThenReturnGoesToArrived() {
        var enRoute = StopMilestonePolicy.StopSnapshot.initial(StopStatus.EN_ROUTE);
        var skipped = StopMilestonePolicy.onSkip(TripStatus.IN_PROGRESS, true, enRoute, "GATE_CLOSED", T1);
        var s1 = (StopMilestonePolicy.MilestoneDecision.Apply) skipped;
        assertThat(s1.outOfOrder()).isFalse();
        assertThat(s1.updated().status()).isEqualTo(StopStatus.SKIPPED);
        assertThat(s1.updated().skipReasonCode()).isEqualTo("GATE_CLOSED");

        // Quay lại điểm đã SKIPPED (Đ-29): nhận STOP_ARRIVED -> sang ARRIVED, không gắn cờ out_of_order
        var returned = StopMilestonePolicy.onArrive(TripStatus.IN_PROGRESS, true, s1.updated(), T2, false);
        var s2 = (StopMilestonePolicy.MilestoneDecision.Apply) returned;
        assertThat(s2.outOfOrder()).isFalse();
        assertThat(s2.updated().status()).isEqualTo(StopStatus.ARRIVED);
        assertThat(s2.updated().arrivedAt()).isEqualTo(T2);
    }

    @Test
    void BR16_cancelledStopOrRecalledTripReturnsConflict() {
        var cancelled = StopMilestonePolicy.StopSnapshot.initial(StopStatus.CANCELLED);
        assertThat(StopMilestonePolicy.onArrive(TripStatus.IN_PROGRESS, true, cancelled, T1, false))
                .isEqualTo(new StopMilestonePolicy.MilestoneDecision.Conflict());

        var pending = StopMilestonePolicy.StopSnapshot.initial(StopStatus.PENDING);
        assertThat(StopMilestonePolicy.onArrive(TripStatus.DRAFT, true, pending, T1, false))
                .isEqualTo(new StopMilestonePolicy.MilestoneDecision.Conflict());
        assertThat(StopMilestonePolicy.onArrive(TripStatus.IN_PROGRESS, false, pending, T1, false))
                .isEqualTo(new StopMilestonePolicy.MilestoneDecision.Conflict());
        assertThat(StopMilestonePolicy.onWorkStart(TripStatus.DRAFT, true, pending, HandledBy.DRIVER, T1))
                .isEqualTo(new StopMilestonePolicy.MilestoneDecision.Conflict());
        assertThat(StopMilestonePolicy.onDepart(TripStatus.DRAFT, true, pending, T1))
                .isEqualTo(new StopMilestonePolicy.MilestoneDecision.Conflict());
        assertThat(StopMilestonePolicy.onSkip(TripStatus.DRAFT, true, pending, "GATE_CLOSED", T1))
                .isEqualTo(new StopMilestonePolicy.MilestoneDecision.Conflict());
    }

    @Test
    void BR16_eventForTransferredStopKeepsDriverResult() {
        var transferred = StopMilestonePolicy.StopSnapshot.initial(StopStatus.TRANSFERRED);
        assertThat(StopMilestonePolicy.onArrive(TripStatus.IN_PROGRESS, true, transferred, T1, false))
                .isEqualTo(new StopMilestonePolicy.MilestoneDecision.Conflict());
        assertThat(StopMilestonePolicy.onSkip(TripStatus.IN_PROGRESS, true, transferred, "GATE_CLOSED", T1))
                .isEqualTo(new StopMilestonePolicy.MilestoneDecision.Conflict());
        // chuyến đã chuyển xe thì mốc giờ mới cũng là xung đột: sự kiện vẫn được giữ, điều phối quyết định
        var pending = StopMilestonePolicy.StopSnapshot.initial(StopStatus.PENDING);
        assertThat(StopMilestonePolicy.onArrive(TripStatus.TRANSFERRED, true, pending, T1, false))
                .isEqualTo(new StopMilestonePolicy.MilestoneDecision.Conflict());
    }

    @Test
    void BR11_decideStartReorderOutOfOrderSkipAndEnRoutePromotion() {
        assertThat(HandledBy.parse("DRIVER")).isEqualTo(HandledBy.DRIVER);
        assertThat(HandledBy.parse("WAREHOUSE")).isEqualTo(HandledBy.WAREHOUSE);
        assertThat(HandledBy.parse("HIRED")).isEqualTo(HandledBy.HIRED);
        assertThat(HandledBy.parse("UNKNOWN")).isNull();
        assertThat(HandledBy.parse(null)).isNull();
        assertThat(HandledBy.parse(" ")).isNull();

        assertThat(StopMilestonePolicy.decideStart(TripStatus.ACCEPTED, true))
                .isEqualTo(new StopMilestonePolicy.StartDecision.Apply(false));
        assertThat(StopMilestonePolicy.decideStart(TripStatus.DISPATCHED, true))
                .isEqualTo(new StopMilestonePolicy.StartDecision.Apply(true));
        assertThat(StopMilestonePolicy.decideStart(TripStatus.IN_PROGRESS, true))
                .isEqualTo(new StopMilestonePolicy.StartDecision.Conflict());
        assertThat(StopMilestonePolicy.decideStart(TripStatus.DRAFT, true))
                .isEqualTo(new StopMilestonePolicy.StartDecision.Conflict());
        assertThat(StopMilestonePolicy.decideStart(TripStatus.ACCEPTED, false))
                .isEqualTo(new StopMilestonePolicy.StartDecision.Conflict());

        // STOP_SKIPPED đến muộn sau khi điểm đã bắt đầu bốc/dỡ -> không lùi về SKIPPED, gắn cờ out_of_order
        var working = new StopMilestonePolicy.StopSnapshot(
                StopStatus.IN_SERVICE, T2, T3, null, null, HandledBy.DRIVER, false, null);
        var lateSkip = (StopMilestonePolicy.MilestoneDecision.Apply)
                StopMilestonePolicy.onSkip(TripStatus.IN_PROGRESS, true, working, "GATE_CLOSED", T1);
        assertThat(lateSkip.outOfOrder()).isTrue();
        assertThat(lateSkip.updated().status()).isEqualTo(StopStatus.IN_SERVICE);
        assertThat(lateSkip.updated().skipReasonCode()).isEqualTo("GATE_CLOSED");

        // STOPS_REORDERED & nextEnRouteStopId
        UUID s1 = UUID.randomUUID();
        UUID s2 = UUID.randomUUID();
        UUID s3 = UUID.randomUUID();
        var stops = List.of(
                new StopMilestonePolicy.OrderedStop(s1, 1, null, StopStatus.PENDING, null, null),
                new StopMilestonePolicy.OrderedStop(s2, 2, null, StopStatus.PENDING, null, null),
                new StopMilestonePolicy.OrderedStop(s3, 3, null, StopStatus.CANCELLED, null, null));

        assertThat(StopMilestonePolicy.decideReorder(TripStatus.IN_PROGRESS, true, stops, List.of()))
                .isEqualTo(new StopMilestonePolicy.ReorderDecision.Rejected("STOP_SEQUENCE_INVALID"));
        assertThat(StopMilestonePolicy.decideReorder(TripStatus.IN_PROGRESS, true, stops, List.of(UUID.randomUUID())))
                .isEqualTo(new StopMilestonePolicy.ReorderDecision.Rejected("STOP_SEQUENCE_INVALID"));
        assertThat(StopMilestonePolicy.decideReorder(TripStatus.DRAFT, true, stops, List.of(s2, s1)))
                .isEqualTo(new StopMilestonePolicy.ReorderDecision.Conflict());
        assertThat(StopMilestonePolicy.decideReorder(TripStatus.IN_PROGRESS, true, stops, List.of(s1)))
                .isEqualTo(new StopMilestonePolicy.ReorderDecision.Conflict());
        assertThat(StopMilestonePolicy.decideReorder(TripStatus.IN_PROGRESS, true, stops, List.of(s2, s1)))
                .isEqualTo(new StopMilestonePolicy.ReorderDecision.Apply(List.of(s2, s1), false));

        var reordered = List.of(
                new StopMilestonePolicy.OrderedStop(s1, 1, 2, StopStatus.PENDING, null, null),
                new StopMilestonePolicy.OrderedStop(s2, 2, 1, StopStatus.PENDING, null, null),
                new StopMilestonePolicy.OrderedStop(s3, 3, null, StopStatus.CANCELLED, null, null));
        assertThat(StopMilestonePolicy.nextEnRouteStopId(TripStatus.ACCEPTED, reordered))
                .isEmpty();
        assertThat(StopMilestonePolicy.nextEnRouteStopId(TripStatus.IN_PROGRESS, reordered))
                .contains(s2);

        // Khi điểm s2 đã DONE nhưng chưa DEPARTED -> chưa chuyển s1 sang EN_ROUTE
        var doneNotDeparted = List.of(
                new StopMilestonePolicy.OrderedStop(s1, 1, 2, StopStatus.PENDING, null, null),
                new StopMilestonePolicy.OrderedStop(s2, 2, 1, StopStatus.DONE, T1, null));
        assertThat(StopMilestonePolicy.nextEnRouteStopId(TripStatus.IN_PROGRESS, doneNotDeparted))
                .isEmpty();

        // Sau khi s2 có departedAt -> s1 sang EN_ROUTE
        var departed = List.of(
                new StopMilestonePolicy.OrderedStop(s1, 1, 2, StopStatus.PENDING, null, null),
                new StopMilestonePolicy.OrderedStop(s2, 2, 1, StopStatus.DONE, T1, T4));
        assertThat(StopMilestonePolicy.nextEnRouteStopId(TripStatus.IN_PROGRESS, departed))
                .contains(s1);
    }
}
