package vn.anlogistics.tms.settlement;

import static org.awaitility.Awaitility.await;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;
import vn.anlogistics.tms.TripScenario;
import vn.anlogistics.tms.shared.FileStorage;
import vn.anlogistics.tms.shared.events.execution.BillableFactsRecorded;

/** Chuyến đã lên bảng kê, chốt và mở lại kỳ, dữ kiện tới sau khi chốt (BR-24, Đ-68). */
abstract class LateChangeScenario extends TripScenario {

    @Autowired
    FileStorage storage;

    @Autowired
    PlatformTransactionManager transactionManager;

    @Autowired
    ApplicationEventPublisher events;

    @Autowired
    JsonMapper json;

    protected record BilledTrip(String orderId, UUID tripId, UUID periodId) {}

    /** Một chuyến thuê ngoài đã xong, mọi sự kiện đã vào dòng bảng kê; dữ kiện ở {@code revision} 1. */
    protected BilledTrip billedTrip(Session dispatcher) {
        String orderId = order(dispatcher, customer());
        UUID tripId = UUID.fromString(createOutsourcedTrip(dispatcher, carrier(), orderId));
        completeByBackfill(dispatcher, tripId.toString(), uploadPhoto());
        await().atMost(Duration.ofSeconds(15))
                .until(() ->
                        jdbc.sql("""
                                select count(*) from settlement.trip_snapshots
                                where trip_id = :trip and trip_data is not null and facts_revision = 1""").param("trip", tripId).query(Long.class).single() == 1L);
        awaitListeners(tripId);
        UUID periodId = jdbc.sql("select period_id from settlement.statement_lines where order_id = :id")
                .param("id", UUID.fromString(orderId))
                .query(UUID.class)
                .single();
        return new BilledTrip(orderId, tripId, periodId);
    }

    /** Mã các việc còn dở của kỳ (Đ-71), để xác nhận khi chốt. */
    protected List<String> findings(Session accountant, UUID periodId) {
        return as(accountant)
                .get("/api/v1/settlement/periods/" + periodId + "/readiness")
                .then()
                .statusCode(200)
                .extract()
                .path("findings.code");
    }

    /** Chốt kỳ, xác nhận mọi việc còn dở. */
    protected void closePeriod(Session accountant, UUID periodId) {
        as(accountant)
                .body(Map.of(
                        "version", periodRowVersion(periodId), "acknowledgedWarnings", findings(accountant, periodId)))
                .post("/api/v1/settlement/periods/" + periodId + "/close")
                .then()
                .statusCode(200);
    }

    protected void reopenPeriod(Session accountant, Session director, UUID periodId) {
        String request = as(accountant)
                .body(Map.of(
                        "version",
                        periodRowVersion(periodId),
                        "reasonCode",
                        "DATA_ERROR",
                        "reasonText",
                        "Bổ sung số liệu km"))
                .post("/api/v1/settlement/periods/" + periodId + "/reopen-requests")
                .then()
                .statusCode(201)
                .extract()
                .path("id");
        as(director)
                .body(Map.of("version", 0))
                .post("/api/v1/settlement/reopen-requests/" + request + "/approve")
                .then()
                .statusCode(200);
    }

    protected long periodRowVersion(UUID periodId) {
        return jdbc.sql("select version from settlement.settlement_periods where id = :id")
                .param("id", periodId)
                .query(Long.class)
                .single();
    }

    protected BillableFactsRecorded lastFacts(UUID tripId) {
        return json.readValue(
                jdbc.sql("""
                                select serialized_event from shared.event_publication
                                where event_type like '%.BillableFactsRecorded' and serialized_event like :trip
                                limit 1""")
                        .param("trip", "%" + tripId + "%")
                        .query(String.class)
                        .single(),
                BillableFactsRecorded.class);
    }

    /** Dữ kiện như lúc chốt, chỉ thay tổng km; {@code km} trống thì giữ nguyên. */
    protected static BillableFactsRecorded withKm(BillableFactsRecorded event, int revision, @Nullable String km) {
        var facts = new ArrayList<>(event.facts());
        if (km != null) {
            var flags = facts.stream()
                    .filter(f -> "TOTAL_KM".equals(f.factType()))
                    .findFirst()
                    .map(BillableFactsRecorded.Fact::flags)
                    .orElse(List.of());
            facts.removeIf(f -> "TOTAL_KM".equals(f.factType()));
            facts.add(new BillableFactsRecorded.Fact(null, null, "TOTAL_KM", new BigDecimal(km), null, flags));
        }
        return new BillableFactsRecorded(
                UUID.randomUUID(), event.occurredAt(), event.companyId(), event.tripId(), revision, facts);
    }

    protected void publish(BillableFactsRecorded event) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> events.publishEvent(event));
        awaitListeners(event.tripId());
    }

    /** Mọi sự kiện nhắc tới chuyến (hoặc kỳ) đã xử lý xong. */
    protected void awaitListeners(UUID subjectId) {
        await().atMost(Duration.ofSeconds(15))
                .until(() -> jdbc.sql("""
                                select count(*) from shared.event_publication
                                where completion_date is null and serialized_event like :trip""")
                                .param("trip", "%" + subjectId + "%")
                                .query(Long.class)
                                .single()
                        == 0);
    }

    protected String uploadPhoto() {
        String key = "proofs/" + company() + "/2026/12/" + UUID.randomUUID() + ".jpg";
        storage.putObject(
                FileStorage.Bucket.PROOFS,
                key,
                new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xD9},
                "image/jpeg");
        return key;
    }

    protected long lineVersion(String orderId) {
        return jdbc.sql("select version from settlement.statement_lines where order_id = :id")
                .param("id", UUID.fromString(orderId))
                .query(Long.class)
                .single();
    }
}
