package vn.anlogistics.tms.reporting;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Dựng dữ liệu vận hành thẳng bằng SQL để mỗi công thức RPT-03 có kết quả biết trước. */
final class ReportingSamples {

    private final JdbcClient jdbc;
    final UUID companyId;

    ReportingSamples(JdbcClient jdbc, UUID companyId) {
        this.jdbc = jdbc;
        this.companyId = companyId;
    }

    UUID customer(String name) {
        UUID id = UUID.randomUUID();
        jdbc.sql("insert into masterdata.customers (id, company_id, code, name) values (?, ?, ?, ?)")
                .params(id, companyId, "C-" + id, name)
                .update();
        return id;
    }

    /** Hồ sơ tài xế kèm người dùng. */
    UUID driver(String fullName) {
        UUID userId = UUID.randomUUID();
        jdbc.sql("insert into identity.users (id, company_id, phone, full_name, password_hash)"
                        + " values (?, ?, ?, ?, 'x')")
                .params(userId, companyId, "+8490" + userId.toString().substring(0, 8), fullName)
                .update();
        UUID id = UUID.randomUUID();
        jdbc.sql("insert into fleet.drivers (id, company_id, user_id) values (?, ?, ?)")
                .params(id, companyId, userId)
                .update();
        return id;
    }

    UUID vehicle(String plate) {
        UUID id = UUID.randomUUID();
        jdbc.sql("insert into fleet.vehicles (id, company_id, plate, plate_normalized, kind, vehicle_type_id)"
                        + " values (?, ?, ?, ?, 'TRUCK', ?)")
                .params(id, companyId, plate, plate + id, UUID.randomUUID())
                .update();
        return id;
    }

    UUID ownTrip(
            @Nullable UUID vehicleId,
            @Nullable UUID driverId,
            String status,
            Instant startedAt,
            @Nullable Instant completedAt,
            @Nullable String odometerStart,
            @Nullable String odometerEnd) {
        UUID id = UUID.randomUUID();
        jdbc.sql("insert into dispatch.trips (id, company_id, code, kind, status, vehicle_id, driver_id,"
                        + " dispatched_at, started_at, completed_at, odometer_start_km, odometer_end_km)"
                        + " values (?, ?, ?, 'OWN', ?, ?, ?, ?, ?, ?, ?::numeric, ?::numeric)")
                .params(
                        id,
                        companyId,
                        "TRP-" + id,
                        status,
                        vehicleId,
                        driverId,
                        at(startedAt),
                        at(startedAt),
                        at(completedAt),
                        odometerStart,
                        odometerEnd)
                .update();
        return id;
    }

    UUID order(UUID customerId, String status, boolean paperworkRequired, Instant createdAt) {
        UUID id = UUID.randomUUID();
        jdbc.sql("insert into ordering.orders (id, company_id, code, type, customer_id, source_channel, status,"
                        + " paperwork_required, created_at) values (?, ?, ?, 'DELIVERY', ?, 'PHONE', ?, ?, ?)")
                .params(id, companyId, "ORD-" + id, customerId, status, paperworkRequired, at(createdAt))
                .update();
        return id;
    }

    UUID point(
            UUID orderId,
            String type,
            int attemptNo,
            @Nullable UUID previousPointId,
            @Nullable Instant windowFrom,
            @Nullable Instant windowTo) {
        UUID id = UUID.randomUUID();
        jdbc.sql("insert into ordering.order_points (id, company_id, order_id, seq, type, attempt_no,"
                        + " previous_point_id, window_from, window_to)"
                        + " values (?, ?, ?, ?, ?, ?, ?, ?, ?)")
                .params(
                        id,
                        companyId,
                        orderId,
                        "PICKUP".equals(type) ? 1 : 2,
                        type,
                        attemptNo,
                        previousPointId,
                        at(windowFrom),
                        at(windowTo))
                .update();
        return id;
    }

    UUID stop(UUID tripId, @Nullable Instant arrivedAt, boolean backfilled) {
        UUID id = UUID.randomUUID();
        jdbc.sql("insert into dispatch.stops (id, company_id, trip_id, seq, status, arrived_at, backfilled)"
                        + " values (?, ?, ?, 1, 'DONE', ?, ?)")
                .params(id, companyId, tripId, at(arrivedAt), backfilled)
                .update();
        return id;
    }

    UUID task(
            UUID stopId,
            UUID orderId,
            UUID pointId,
            @Nullable Instant completedAt,
            int requiredPhotos,
            boolean signatureRequired,
            @Nullable String recipientName) {
        UUID id = UUID.randomUUID();
        jdbc.sql("insert into dispatch.stop_tasks (id, company_id, stop_id, order_id, order_point_id, status,"
                        + " completed_at, required_photos, signature_required, recipient_name_required,"
                        + " recipient_name) values (?, ?, ?, ?, ?, 'DONE', ?, ?, ?, true, ?)")
                .params(
                        id,
                        companyId,
                        stopId,
                        orderId,
                        pointId,
                        at(completedAt),
                        requiredPhotos,
                        signatureRequired,
                        recipientName)
                .update();
        return id;
    }

    void assignment(UUID tripId, String action, Instant occurredAt) {
        jdbc.sql("insert into dispatch.trip_assignments (company_id, trip_id, action, occurred_at)"
                        + " values (?, ?, ?, ?)")
                .params(companyId, tripId, action, at(occurredAt))
                .update();
    }

    UUID event(UUID tripId, String type, Instant deviceTime, Instant serverTime) {
        UUID id = UUID.randomUUID();
        jdbc.sql("insert into execution.driver_events (id, company_id, trip_id, type, device_time, server_time,"
                        + " source, result) values (?, ?, ?, ?, ?, ?, 'DRIVER_APP', 'APPLIED')")
                .params(id, companyId, tripId, type, at(deviceTime), at(serverTime))
                .update();
        return id;
    }

    void proof(UUID eventId, @Nullable UUID stopTaskId, String kind) {
        jdbc.sql("insert into execution.proofs (id, company_id, event_id, stop_task_id, kind, s3_key, sha256,"
                        + " content_type, bytes, captured_at)"
                        + " values (?, ?, ?, ?, ?, 'k', 'h', 'image/jpeg', 1, now())")
                .params(UUID.randomUUID(), companyId, eventId, stopTaskId, kind)
                .update();
    }

    void fact(UUID tripId, @Nullable UUID stopId, String type, @Nullable String value, String flags) {
        jdbc.sql("insert into execution.billable_facts (id, company_id, trip_id, stop_id, fact_type,"
                        + " value_numeric, flags) values (?, ?, ?, ?, ?, ?::numeric, ?::text[])")
                .params(UUID.randomUUID(), companyId, tripId, stopId, type, value, flags)
                .update();
    }

    void paperwork(UUID orderId, UUID customerId, @Nullable Instant receivedAt) {
        jdbc.sql("insert into documents.paperwork (id, company_id, order_id, customer_id, status, received_at)"
                        + " values (?, ?, ?, ?, ?, ?)")
                .params(
                        UUID.randomUUID(),
                        companyId,
                        orderId,
                        customerId,
                        receivedAt == null ? "NOT_COLLECTED" : "RECEIVED_BY_OFFICE",
                        at(receivedAt))
                .update();
    }

    void devicePoint(UUID vehicleId, Instant recordedAt) {
        jdbc.sql("insert into tracking.location_points (company_id, vehicle_id, source, recorded_at, geo)"
                        + " values (?, ?, 'DEVICE', ?, 'SRID=4326;POINT(106.7 10.8)')")
                .params(companyId, vehicleId, at(recordedAt))
                .update();
    }

    private static @Nullable Timestamp at(@Nullable Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }
}
