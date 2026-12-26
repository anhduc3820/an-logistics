package vn.anlogistics.tms.dispatch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import vn.anlogistics.tms.ConcurrentTransactions;
import vn.anlogistics.tms.TripScenario;
import vn.anlogistics.tms.dispatch.application.AssignTripUseCase;
import vn.anlogistics.tms.dispatch.application.CreateTripUseCase;
import vn.anlogistics.tms.dispatch.application.DispatchTripUseCase;
import vn.anlogistics.tms.dispatch.application.TransferTripUseCase;
import vn.anlogistics.tms.dispatch.domain.TripKind;
import vn.anlogistics.tms.dispatch.infrastructure.TripAssignmentStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.order.application.CancelOrderUseCase;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/** Hai người làm cùng lúc: T-05 (một xe hai chuyến) và T-06 (đơn huỷ khi đang xếp), ENG-106. */
class PlanningRaceIT extends TripScenario {

    // xa các chuyến của TripScenario.createTrip để không vướng trùng lịch ngoài ý muốn
    private static final Instant BASE = Instant.parse("2090-01-01T00:00:00Z");
    private static final AtomicInteger SLOTS = new AtomicInteger();

    @Autowired
    PlatformTransactionManager transactionManager;

    @Autowired
    AssignTripUseCase assignTrip;

    @Autowired
    TripStore store;

    @Autowired
    TripAssignmentStore assignments;

    @Autowired
    CreateTripUseCase createTrip;

    @Autowired
    DispatchTripUseCase dispatchTrip;

    @Autowired
    CancelOrderUseCase cancelOrder;

    @Autowired
    TransferTripUseCase transferTrip;

    private ConcurrentTransactions parallel;
    private Session dispatcher;
    private Actor actor;
    private Instant start;

    @BeforeEach
    void openTransactions() {
        parallel = new ConcurrentTransactions(jdbc, transactionManager);
        dispatcher = login("DISPATCHER");
        actor = new Actor(dispatcher.userId(), company(), Set.of("DISPATCHER"));
        start = BASE.plus(Duration.ofDays(SLOTS.incrementAndGet()));
    }

    @AfterEach
    void closeTransactions() {
        parallel.close();
    }

    @Test
    void BR09_T05_secondParallelAssignmentIsWarnedAboutTheOverlap() {
        var driver = driver();
        UUID vehicle = vehicle();
        UUID one = plan(order(dispatcher, customer()));
        UUID two = plan(order(dispatcher, customer()));

        var first = parallel.start(actor, () -> assignTrip.handle(assignment(one, vehicle, driver)));
        first.awaitWorked();
        var second = parallel.start(actor, () -> assignTrip.handle(assignment(two, vehicle, driver)));
        assertThat(second.awaitWorkedOrBlocked()).isTrue();
        first.commit();

        assertThatThrownBy(second::commit).isInstanceOfSatisfying(BusinessRuleViolation.class, e -> {
            assertThat(e.code()).isEqualTo(ErrorCode.WARNINGS_NOT_ACKNOWLEDGED);
            assertThat(e.details()).extracting(FieldViolation::code).contains("SCHEDULE_OVERLAP");
        });
        assertThat(openTripsOf(vehicle)).containsExactly(one);
    }

    /** Người đợi mã nhỏ không được giữ sẵn mã lớn, nếu không hai chuyến gán chéo sẽ khoá nhau. */
    @Test
    void BR09_resourcesAreLockedInIdOrder() {
        var sorted = Stream.of(UUID.randomUUID(), UUID.randomUUID()).sorted().toList();

        var holder = parallel.start(actor, () -> lock(List.of(sorted.getFirst())));
        holder.awaitWorked();
        var crossed = parallel.start(actor, () -> lock(sorted.reversed()));
        assertThat(crossed.awaitWorkedOrBlocked()).isTrue();
        var probe = parallel.start(actor, () -> lock(List.of(sorted.getLast())));

        assertThat(probe.awaitWorkedOrBlocked()).isFalse();
        probe.commit();
        holder.commit();
        crossed.commit();
    }

    @Test
    void BR09_lockThatIsNotFreeInTimeAnswers503AndWritesNothing() {
        var driver = driver();
        UUID trip = plan(order(dispatcher, customer()));
        var holder = parallel.start(actor, () -> lock(List.of(driver.driverId())));
        holder.awaitWorked();

        as(dispatcher)
                .body(Map.of(
                        "vehicleId", vehicle().toString(),
                        "driverId", driver.driverId().toString(),
                        "version", 0))
                .post("/api/v1/trips/" + trip + "/assign")
                .then()
                .statusCode(503)
                .header("Retry-After", notNullValue())
                .body("code", equalTo("SERVICE_UNAVAILABLE"));

        holder.commit();
        assertThat(tripVersion(dispatcher, trip.toString())).isZero();
    }

    private boolean lock(List<UUID> resources) {
        assignments.lockResources(company(), resources);
        return true;
    }

    @Test
    void BR04_T06_cancellationWaitsForPlanningAndThenLeavesTheTrip() {
        String order = order(dispatcher, customer());

        var planning = parallel.start(actor, () -> createTrip.handle(trip(List.of(UUID.fromString(order)))));
        planning.awaitWorked();
        var cancelling = parallel.start(actor, () -> cancelOrder.handle(cancellation(order)));
        assertThat(cancelling.awaitWorkedOrBlocked()).isTrue();
        planning.commit();
        cancelling.commit();
        awaitListeners(order);

        assertThat(cancelledOrdersWithPendingTask()).doesNotContain(UUID.fromString(order));
    }

    @Test
    void BR04_T06_planningWaitsForCancellationAndIsRefused() {
        String order = order(dispatcher, customer());

        var cancelling = parallel.start(actor, () -> cancelOrder.handle(cancellation(order)));
        cancelling.awaitWorked();
        var planning = parallel.start(actor, () -> createTrip.handle(trip(List.of(UUID.fromString(order)))));
        assertThat(planning.awaitWorkedOrBlocked()).isTrue();
        cancelling.commit();

        assertNotAssignable(planning);
        awaitListeners(order);
        assertThat(cancelledOrdersWithPendingTask()).doesNotContain(UUID.fromString(order));
    }

    @Test
    void BR03_twoTripsPlannedFromTheSameOrdersGiveOneTrip() {
        var one = UUID.fromString(order(dispatcher, customer()));
        var two = UUID.fromString(order(dispatcher, customer()));

        var first = parallel.start(actor, () -> createTrip.handle(trip(List.of(one, two))));
        first.awaitWorked();
        var second = parallel.start(actor, () -> createTrip.handle(trip(List.of(two, one))));
        assertThat(second.awaitWorkedOrBlocked()).isTrue();
        first.commit();

        assertNotAssignable(second);
    }

    /** Đơn đã huỷ nhưng việc nền gỡ đơn khỏi chuyến còn đang đợi khoá chuyến. */
    @Test
    void BR04_dispatchRefusesATripWhoseOrderWasJustCancelled() {
        String order = order(dispatcher, customer());
        UUID trip = plan(order);
        assignTrip(trip);
        awaitListeners(order);

        var dispatching = parallel.start(actor, () -> {
            long version =
                    store.findByIdForUpdate(company(), trip).orElseThrow().version();
            parallel.start(actor, () -> cancelOrder.handle(cancellation(order))).commit();
            return dispatchTrip.handle(new DispatchTripUseCase.Command(trip, List.of(), version));
        });

        assertRefusedForCancelledOrder(dispatching, order);
        awaitListeners(order);
        assertThat(cancelledOrdersWithPendingTask()).doesNotContain(UUID.fromString(order));
    }

    /** Như trên nhưng điều phối chuyển chuyến vì xe hỏng: đơn đã huỷ không được sang chuyến mới. */
    @Test
    void BR26_transferRefusesATripWhoseOrderWasJustCancelled() {
        String order = order(dispatcher, customer());
        UUID trip = runningTrip(order);

        var transferring = parallel.start(actor, () -> {
            long version =
                    store.findByIdForUpdate(company(), trip).orElseThrow().version();
            parallel.start(actor, () -> cancelOrder.handle(cancellation(order))).commit();
            return transferTrip.handle(transfer(trip, version));
        });

        assertRefusedForCancelledOrder(transferring, order);
        awaitListeners(order);
        assertThat(tripsTransferredFrom(trip)).isEmpty();
        assertThat(cancelledOrdersWithPendingTask()).doesNotContain(UUID.fromString(order));
    }

    @Test
    void BR26_cancellationWaitsForTheTransferAndThenLeavesTheNewTrip() {
        String order = order(dispatcher, customer());
        UUID trip = runningTrip(order);
        long version = tripVersion(dispatcher, trip.toString());

        var transferring = parallel.start(actor, () -> transferTrip.handle(transfer(trip, version)));
        transferring.awaitWorked();
        var cancelling = parallel.start(actor, () -> cancelOrder.handle(cancellation(order)));
        assertThat(cancelling.awaitWorkedOrBlocked()).isTrue();
        transferring.commit();
        cancelling.commit();
        awaitListeners(order);

        assertThat(tripsTransferredFrom(trip)).hasSize(1);
        assertThat(cancelledOrdersWithPendingTask()).doesNotContain(UUID.fromString(order));
    }

    private UUID runningTrip(String order) {
        UUID trip = plan(order);
        assignTrip(trip);
        awaitListeners(order);
        jdbc.sql("update dispatch.trips set status = 'IN_PROGRESS', started_at = now() where id = :id")
                .param("id", trip)
                .update();
        return trip;
    }

    private static TransferTripUseCase.Command transfer(UUID trip, long version) {
        return new TransferTripUseCase.Command(trip, "BREAKDOWN", "Hỏng máy", version);
    }

    private List<UUID> tripsTransferredFrom(UUID trip) {
        return jdbc.sql("select id from dispatch.trips where transferred_from_trip_id = :id")
                .param("id", trip)
                .query(UUID.class)
                .list();
    }

    private void assertRefusedForCancelledOrder(ConcurrentTransactions.Held<?> work, String order) {
        String code = jdbc.sql("select code from ordering.orders where id = :id")
                .param("id", UUID.fromString(order))
                .query(String.class)
                .single();
        assertThatThrownBy(work::commit).isInstanceOfSatisfying(BusinessRuleViolation.class, e -> {
            assertThat(e.code()).isEqualTo(ErrorCode.INVALID_STATE_TRANSITION);
            assertThat(e.details()).singleElement().satisfies(d -> {
                assertThat(d.code()).isEqualTo("ORDER_CANCELLED");
                assertThat(d.message()).contains(code);
            });
        });
    }

    private void assignTrip(UUID trip) {
        var driver = driver();
        UUID vehicle = vehicle();
        parallel.start(actor, () -> assignTrip.handle(assignment(trip, vehicle, driver)))
                .commit();
    }

    private static void assertNotAssignable(ConcurrentTransactions.Held<?> planning) {
        assertThatThrownBy(planning::commit).isInstanceOfSatisfying(BusinessRuleViolation.class, e -> {
            assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_FAILED);
            assertThat(e.details()).extracting(FieldViolation::code).containsExactly("ORDER_NOT_ASSIGNABLE");
        });
    }

    @Test
    void BR04_T06_orderCancelledAfterPlanningLeavesTheTrip() {
        String order = order(dispatcher, customer());
        plan(order);
        awaitListeners(order);

        parallel.start(actor, () -> cancelOrder.handle(cancellation(order))).commit();
        awaitListeners(order);

        assertThat(cancelledOrdersWithPendingTask()).doesNotContain(UUID.fromString(order));
    }

    private UUID plan(String... orderIds) {
        var view = parallel.start(
                        actor,
                        () -> createTrip.handle(trip(
                                List.of(orderIds).stream().map(UUID::fromString).toList())))
                .commit();
        return view.id();
    }

    private CreateTripUseCase.Command trip(List<UUID> orderIds) {
        return new CreateTripUseCase.Command(orderIds, start, start.plus(Duration.ofHours(8)), TripKind.OWN, null);
    }

    private static AssignTripUseCase.Command assignment(UUID trip, UUID vehicle, Driver driver) {
        return new AssignTripUseCase.Command(trip, vehicle, null, driver.driverId(), List.of(), 0);
    }

    private CancelOrderUseCase.Command cancellation(String order) {
        long version = jdbc.sql("select version from ordering.orders where id = :id")
                .param("id", UUID.fromString(order))
                .query(Long.class)
                .single();
        return new CancelOrderUseCase.Command(UUID.fromString(order), "CUSTOMER_CANCELLED", null, version);
    }

    private List<UUID> openTripsOf(UUID vehicle) {
        return jdbc.sql("select id from dispatch.trips where vehicle_id = :id and status = 'DRAFT'")
                .param("id", vehicle)
                .query(UUID.class)
                .list();
    }

    private List<UUID> cancelledOrdersWithPendingTask() {
        return jdbc.sql("""
                        select distinct o.id from ordering.orders o
                        join dispatch.stop_tasks t on t.order_id = o.id and t.status = 'PENDING'
                        where o.status = 'CANCELLED'""").query(UUID.class).list();
    }

    /** Mọi sự kiện nhắc tới đơn đã xử lý xong. */
    private void awaitListeners(String order) {
        await().atMost(Duration.ofSeconds(15))
                .until(() -> jdbc.sql("""
                                select count(*) from shared.event_publication
                                where completion_date is null and serialized_event like :order""")
                                .param("order", "%" + order + "%")
                                .query(Long.class)
                                .single()
                        == 0);
    }
}
