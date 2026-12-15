package vn.anlogistics.tms.notification.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.notification.domain.TrackedOrder.Photo;
import vn.anlogistics.tms.notification.domain.TrackedOrder.Plan;
import vn.anlogistics.tms.notification.domain.TrackedOrder.PlanStop;
import vn.anlogistics.tms.notification.domain.TrackedOrder.Point;

/** Bản chiếu theo dõi đơn dựng từ sự kiện (TRK-04, Đ-47). */
class TrackedOrderTest {

    private static final Instant T0 = Instant.parse("2026-12-15T01:00:00Z");
    private static final Instant T1 = Instant.parse("2026-12-15T02:00:00Z");
    private static final UUID ORDER = UUID.randomUUID();
    private static final UUID OTHER_ORDER = UUID.randomUUID();
    private static final UUID TRIP = UUID.randomUUID();
    private static final UUID VEHICLE = UUID.randomUUID();
    private static final UUID PICKUP = UUID.randomUUID();
    private static final UUID DELIVERY = UUID.randomUUID();

    private static Point point(UUID id, String type, int seq) {
        return Point.planned(id, type, seq, "Kho " + seq, null, null);
    }

    private static TrackedOrder order() {
        return TrackedOrder.create(
                ORDER,
                UUID.randomUUID(),
                UUID.randomUUID(),
                "DH-001",
                "STANDARD",
                List.of(point(PICKUP, "PICKUP", 1), point(DELIVERY, "DELIVERY", 2)));
    }

    @Test
    void TRK04_createdOrderStartsUnassignedWithoutTrip() {
        var order = order();

        assertThat(order.status()).isEqualTo("UNASSIGNED");
        assertThat(order.tripId()).isNull();
        assertThat(order.nextStopIsOwn()).isFalse();
        assertThat(order.points()).extracting(Point::seq).containsExactly(1, 2);
    }

    @Test
    void TRK04_replacingPointsKeepsProgressOfPointsThatSurvive() {
        var done = order().withPointCompleted(PICKUP, "DONE", T0, T1, List.of(new Photo(UUID.randomUUID(), "k1")));
        var newDelivery = UUID.randomUUID();

        var updated = done.withPoints(List.of(point(PICKUP, "PICKUP", 1), point(newDelivery, "DELIVERY", 2)));

        assertThat(updated.points().get(0).result()).isEqualTo("DONE");
        assertThat(updated.points().get(0).photos()).hasSize(1);
        assertThat(updated.points().get(1).orderPointId()).isEqualTo(newDelivery);
        assertThat(updated.points().get(1).result()).isNull();
    }

    @Test
    void TRK04_marksPointDoneOnStopTaskCompleted() {
        var updated = order().withPointCompleted(DELIVERY, "DONE", T0, T1, List.of(new Photo(UUID.randomUUID(), "k")));

        var point = updated.points().get(1);
        assertThat(point.result()).isEqualTo("DONE");
        assertThat(point.arrivedAt()).isEqualTo(T0);
        assertThat(point.completedAt()).isEqualTo(T1);
        assertThat(point.photos()).hasSize(1);
        assertThat(updated.points().get(0).result()).isNull();
    }

    @Test
    void TRK04_completionOfUnknownPointChangesNothing() {
        var base = order();

        assertThat(base.withPointCompleted(UUID.randomUUID(), "DONE", T0, T1, List.of()))
                .isEqualTo(base);
    }

    @Test
    void TRK04_terminalStatusSetsFinishedAtAndReopenClearsIt() {
        var done = order().withStatus("DONE", T1);
        assertThat(done.finishedAt()).isEqualTo(T1);

        var reopened = done.withStatus("RESCHEDULED", T1.plusSeconds(60));
        assertThat(reopened.finishedAt()).isNull();
        assertThat(reopened.status()).isEqualTo("RESCHEDULED");

        assertThat(order().withStatus("IN_TRANSIT", T0).finishedAt()).isNull();
        assertThat(order().withStatus("CANCELLED", T0).finishedAt()).isEqualTo(T0);
    }

    @Test
    void TRK04_nextStopIsOwnOnlyWhenEarliestUnfinishedStopHasOrder() {
        var planOwnFirst = new Plan(
                TRIP,
                "IN_PROGRESS",
                VEHICLE,
                List.of(
                        new PlanStop(UUID.randomUUID(), 2, List.of(OTHER_ORDER), false),
                        new PlanStop(UUID.randomUUID(), 1, List.of(ORDER, OTHER_ORDER), false)),
                T1);
        assertThat(order().withPlan(planOwnFirst).nextStopIsOwn()).isTrue();

        var planOtherFirst = new Plan(
                TRIP,
                "IN_PROGRESS",
                VEHICLE,
                List.of(
                        new PlanStop(UUID.randomUUID(), 1, List.of(OTHER_ORDER), false),
                        new PlanStop(UUID.randomUUID(), 2, List.of(ORDER), false)),
                T1);
        var other = order().withPlan(planOtherFirst);
        assertThat(other.nextStopIsOwn()).isFalse();
        assertThat(other.tripId()).isEqualTo(TRIP);
        assertThat(other.vehicleId()).isEqualTo(VEHICLE);
    }

    @Test
    void TRK04_finishedStopIsSkippedWhenFindingNextStop() {
        var plan = new Plan(
                TRIP,
                "IN_PROGRESS",
                VEHICLE,
                List.of(
                        new PlanStop(UUID.randomUUID(), 1, List.of(OTHER_ORDER), true),
                        new PlanStop(UUID.randomUUID(), 2, List.of(ORDER), false)),
                T1);

        assertThat(order().withPlan(plan).nextStopIsOwn()).isTrue();
    }

    @Test
    void TRK04_noPositionWhenTripNotInProgress() {
        var plan = new Plan(
                TRIP, "DISPATCHED", VEHICLE, List.of(new PlanStop(UUID.randomUUID(), 1, List.of(ORDER), false)), T1);

        var updated = order().withPlan(plan);

        assertThat(updated.nextStopIsOwn()).isFalse();
        assertThat(updated.tripId()).isEqualTo(TRIP);
    }

    @Test
    void TRK04_noPositionWhenAllStopsFinished() {
        var plan = new Plan(
                TRIP, "IN_PROGRESS", VEHICLE, List.of(new PlanStop(UUID.randomUUID(), 1, List.of(ORDER), true)), T1);

        assertThat(order().withPlan(plan).nextStopIsOwn()).isFalse();
    }

    @Test
    void TRK04_orderRemovedFromTripLosesTripAndPosition() {
        var onTrip = order().withPlan(new Plan(
                TRIP, "IN_PROGRESS", VEHICLE, List.of(new PlanStop(UUID.randomUUID(), 1, List.of(ORDER), false)), T1));
        assertThat(onTrip.nextStopIsOwn()).isTrue();

        var removed = onTrip.withPlan(new Plan(
                TRIP,
                "IN_PROGRESS",
                VEHICLE,
                List.of(new PlanStop(UUID.randomUUID(), 1, List.of(OTHER_ORDER), false)),
                T1));

        assertThat(removed.tripId()).isNull();
        assertThat(removed.vehicleId()).isNull();
        assertThat(removed.nextStopIsOwn()).isFalse();
    }

    @Test
    void TRK04_planOfAnotherTripDoesNotTouchOrderOnDifferentTrip() {
        var onTrip = order().withPlan(new Plan(
                TRIP, "IN_PROGRESS", VEHICLE, List.of(new PlanStop(UUID.randomUUID(), 1, List.of(ORDER), false)), T1));

        var unrelated = new Plan(UUID.randomUUID(), "IN_PROGRESS", VEHICLE, List.of(), T1);

        assertThat(onTrip.withPlan(unrelated)).isEqualTo(onTrip);
    }

    @Test
    void TRK04_tripEndedOrCancelledClearsPosition() {
        var onTrip = order().withPlan(new Plan(
                TRIP, "IN_PROGRESS", VEHICLE, List.of(new PlanStop(UUID.randomUUID(), 1, List.of(ORDER), false)), T1));

        var completed = onTrip.withPlan(new Plan(
                TRIP, "COMPLETED", VEHICLE, List.of(new PlanStop(UUID.randomUUID(), 1, List.of(ORDER), true)), T1));

        assertThat(completed.nextStopIsOwn()).isFalse();
    }

    @Test
    void TRK04_staleTripPlanIsIgnored() {
        var stops = List.of(new PlanStop(UUID.randomUUID(), 1, List.of(ORDER), false));
        var newer = order().withPlan(new Plan(TRIP, "IN_PROGRESS", VEHICLE, stops, T1));

        var older = newer.withPlan(new Plan(TRIP, "DISPATCHED", VEHICLE, stops, T0));

        assertThat(older).isEqualTo(newer);
        assertThat(older.nextStopIsOwn()).isTrue();
    }

    @Test
    void TRK04_finishedAtKeepsFirstTerminalMoment() {
        var done = order().withStatus("DONE", T0);

        assertThat(done.withStatus("DONE_WITH_ISSUES", T1).finishedAt()).isEqualTo(T0);
    }

    @Test
    void TRK04_photosAreListedInPointOrder() {
        var p1 = new Photo(UUID.randomUUID(), "k1");
        var p2 = new Photo(UUID.randomUUID(), "k2");
        var done = order().withPointCompleted(DELIVERY, "DONE", T0, T1, List.of(p2))
                .withPointCompleted(PICKUP, "DONE", T0, T1, List.of(p1));

        assertThat(done.allPhotos()).containsExactly(p1, p2);
    }

    @Test
    void TRK04_showsPositionOnlyWhenNextStopIsOwnVehicleKnownAndOrderOpen() {
        var stops = List.of(new PlanStop(UUID.randomUUID(), 1, List.of(ORDER), false));
        var own = order().withPlan(new Plan(TRIP, "IN_PROGRESS", VEHICLE, stops, T1));
        assertThat(own.showsVehiclePosition()).isTrue();
        assertThat(own.withStatus("DONE", T1).showsVehiclePosition()).isFalse();
        assertThat(order().showsVehiclePosition()).isFalse();
        var noVehicle = order().withPlan(new Plan(TRIP, "IN_PROGRESS", null, stops, T1));
        assertThat(noVehicle.showsVehiclePosition()).isFalse();
    }

    @Test
    void TRK04_pointOfOrderIsLookedUpByIdOnly() {
        var found = order().point(DELIVERY);
        assertThat(found).isPresent();
        assertThat(order().point(UUID.randomUUID())).isEmpty();
    }
}
