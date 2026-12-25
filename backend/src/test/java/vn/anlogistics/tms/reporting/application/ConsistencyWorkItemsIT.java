package vn.anlogistics.tms.reporting.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.PlatformTransactionManager;
import vn.anlogistics.tms.TripScenario;
import vn.anlogistics.tms.reporting.infrastructure.ConsistencyQueries;
import vn.anlogistics.tms.shared.IdGenerator;

/** TC-112-I1: mỗi bản ghi lệch có đúng một việc đang mở; đóng mà chưa sửa thì lần sau mở lại (Đ-74). */
class ConsistencyWorkItemsIT extends TripScenario {

    @Autowired
    private ConsistencyQueries queries;

    @Autowired
    private PlatformTransactionManager transactions;

    @Autowired
    private ApplicationEventPublisher events;

    @Autowired
    private IdGenerator ids;

    @Test
    void sameViolationGivesOneOpenItemUntilItIsClosed() {
        var dispatcher = login("DISPATCHER");
        String lost = order(dispatcher, customer());
        Timestamp old = Timestamp.from(Instant.now().minus(Duration.ofHours(1)));
        jdbc.sql("update ordering.orders set status = 'ASSIGNED', updated_at = :old where id = :id")
                .param("old", old)
                .param("id", UUID.fromString(lost))
                .update();
        String trip = createTrip(dispatcher, order(dispatcher, customer()));
        jdbc.sql("""
                        update dispatch.trips
                        set status = 'COMPLETED', completed_at = :old, updated_at = :old, odometer_start_km = 100,
                            odometer_end_km = 150
                        where id = :id""").param("old", old).param("id", UUID.fromString(trip)).update();

        run();
        run();
        assertThat(items("lost_orders", lost)).containsExactly("OPEN");
        assertThat(items("trip_km", trip)).containsExactly("OPEN");
        assertThat(jdbc.sql(
                                "select trip_id::text from dispatch.work_items where source_ref_type = 'Consistency.trip_km'"
                                        + " and source_ref_id = :id")
                        .param("id", UUID.fromString(trip))
                        .query(String.class)
                        .single())
                .isEqualTo(trip);

        jdbc.sql("update dispatch.work_items set status = 'CLOSED' where source_ref_id in (:ids)")
                .param("ids", List.of(UUID.fromString(lost), UUID.fromString(trip)))
                .update();
        jdbc.sql("update dispatch.trips set odometer_end_km = null, updated_at = :old where id = :id")
                .param("old", old)
                .param("id", UUID.fromString(trip))
                .update();
        run();
        assertThat(items("lost_orders", lost)).containsExactlyInAnyOrder("CLOSED", "OPEN");
        assertThat(items("trip_km", trip)).containsExactly("CLOSED");
    }

    private void run() {
        new ConsistencyCheckJob(queries, Clock.systemUTC(), new SimpleMeterRegistry(), transactions, events, ids)
                .check();
        await().atMost(Duration.ofSeconds(20))
                .untilAsserted(() ->
                        assertThat(jdbc.sql("""
                                        select count(*) from shared.event_publication
                                        where event_type like '%ConsistencyIssueFound' and completion_date is null""").query(Integer.class).single()).isZero());
    }

    private List<String> items(String check, String entity) {
        return jdbc.sql("select status from dispatch.work_items where source_ref_type = :type and source_ref_id = :id")
                .param("type", "Consistency." + check)
                .param("id", UUID.fromString(entity))
                .query(String.class)
                .list();
    }
}
