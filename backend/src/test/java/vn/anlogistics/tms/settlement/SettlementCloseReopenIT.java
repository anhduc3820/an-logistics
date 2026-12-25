package vn.anlogistics.tms.settlement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.equalTo;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import vn.anlogistics.tms.ConcurrentTransactions;
import vn.anlogistics.tms.dispatch.application.ApproveCorrectionUseCase;
import vn.anlogistics.tms.settlement.application.ClosePeriodUseCase;
import vn.anlogistics.tms.shared.Actor;

/** P15-T03: chốt kỳ có phiên bản bất biến, khoá đơn/chuyến, mở lại kỳ và so sánh phiên bản (RPT-02, BR-24, BR-25). */
class SettlementCloseReopenIT extends LateChangeScenario {

    @Autowired
    ClosePeriodUseCase closePeriod;

    @Autowired
    ApproveCorrectionUseCase approveCorrection;

    @Test
    void BR24_BR25_closeBlocksOrderAndTripEdits_versionIsImmutable_reopenByDirectorCreatesVersion2AndDiffWorks() {
        var dispatcher = login("DISPATCHER");
        var accountant = login("ACCOUNTANT");
        var director = login("DIRECTOR");
        UUID customerId = customer();
        UUID carrierId = carrier();

        String orderId = order(dispatcher, customerId);
        String tripId = createOutsourcedTrip(dispatcher, carrierId, orderId);
        completeByBackfill(dispatcher, tripId, uploadPhoto());
        jdbc.sql("update dispatch.trips set odometer_start_km = 100.0, odometer_end_km = 200.0 where id = :id")
                .param("id", UUID.fromString(tripId))
                .update();

        await().atMost(Duration.ofSeconds(15))
                .until(() -> jdbc.sql("select count(*) from settlement.statement_lines where order_id = :orderId"
                                        + " and data->>'vehiclePlate' is not null and 'backfilled' = any(flags)")
                                .param("orderId", UUID.fromString(orderId))
                                .query(Long.class)
                                .single()
                        == 1L);

        UUID periodId = jdbc.sql("select period_id from settlement.statement_lines where order_id = :orderId")
                .param("orderId", UUID.fromString(orderId))
                .query(UUID.class)
                .single();

        // Chốt kỳ lần 1 -> phiên bản 1
        String v1Checksum = as(accountant)
                .body(Map.of("version", 0))
                .post("/api/v1/settlement/periods/" + periodId + "/close")
                .then()
                .statusCode(200)
                .body("period.status", equalTo("CLOSED"))
                .body("period.currentVersion", equalTo(1))
                .body("version.versionNo", equalTo(1))
                .extract()
                .path("version.checksum");

        // RPT-01: kế toán ghi ngày khách xác nhận, rồi xuất phiên bản đã chốt ra Excel và PDF
        as(accountant)
                .body(Map.of("version", 1, "confirmedOn", "2026-12-05", "confirmedBy", "Kế toán khách"))
                .post("/api/v1/settlement/periods/" + periodId + "/customer-confirmation")
                .then()
                .statusCode(200)
                .body("customerConfirmedOn", equalTo("2026-12-05"));
        for (String format : List.of("xlsx", "pdf")) {
            String jobId = as(accountant)
                    .get("/api/v1/settlement/periods/" + periodId + "/export?format=" + format)
                    .then()
                    .statusCode(200)
                    .body("status", equalTo("DONE"))
                    .extract()
                    .path("jobId");
            as(accountant)
                    .get("/api/v1/exports/" + jobId)
                    .then()
                    .statusCode(200)
                    .body("status", equalTo("DONE"));
        }

        // BR24_versionIsImmutable: UPDATE và DELETE trên statement_versions bị trigger/DB từ chối
        assertThatThrownBy(
                        () -> jdbc.sql("update settlement.statement_versions set line_count = 99 where period_id = :p")
                                .param("p", periodId)
                                .update())
                .isInstanceOf(DataAccessException.class);

        assertThatThrownBy(() -> jdbc.sql("delete from settlement.statement_versions where period_id = :p")
                        .param("p", periodId)
                        .update())
                .isInstanceOf(DataAccessException.class);

        // Chờ PeriodClosed khoá đơn và chuyến
        await().atMost(Duration.ofSeconds(15))
                .until(() -> jdbc.sql("select cardinality(locked_period_ids) from ordering.orders where id = :id")
                                        .param("id", UUID.fromString(orderId))
                                        .query(Integer.class)
                                        .single()
                                == 1
                        && jdbc.sql("select cardinality(locked_period_ids) from dispatch.trips where id = :id")
                                        .param("id", UUID.fromString(tripId))
                                        .query(Integer.class)
                                        .single()
                                == 1);

        // BR24_closedPeriodBlocksOrderEdit: sửa đơn thuộc kỳ đã chốt -> 422 PERIOD_CLOSED
        long orderVer = ((Number) as(dispatcher)
                        .get("/api/v1/orders/" + orderId)
                        .then()
                        .statusCode(200)
                        .extract()
                        .path("order.version"))
                .longValue();
        as(dispatcher)
                .body(Map.of(
                        "sourceChannel", "PHONE",
                        "notes", "Thử sửa sau khi chốt",
                        "points", orderPoints(),
                        "reasonCode", "DATA_ENTRY_ERROR",
                        "version", orderVer))
                .put("/api/v1/orders/" + orderId)
                .then()
                .statusCode(422)
                .body("code", equalTo("PERIOD_CLOSED"));

        // BR24_closedPeriodBlocksTripCorrection: sửa số liệu chuyến thuộc kỳ đã chốt -> 422 PERIOD_CLOSED
        as(dispatcher)
                .body(Map.of(
                        "field",
                        "ODOMETER_END",
                        "newValue",
                        "205.0",
                        "reasonCode",
                        "ODOMETER_MISREAD",
                        "reasonText",
                        "Đọc nhầm đồng hồ"))
                .post("/api/v1/trips/" + tripId + "/corrections")
                .then()
                .statusCode(422)
                .body("code", equalTo("PERIOD_CLOSED"));

        // Kế toán đề nghị mở lại kỳ (BR-25)
        String reopenReqId = as(accountant)
                .body(Map.of("version", 2, "reasonCode", "DATA_ERROR", "reasonText", "Bổ sung số liệu km"))
                .post("/api/v1/settlement/periods/" + periodId + "/reopen-requests")
                .then()
                .statusCode(201)
                .body("status", equalTo("PENDING"))
                .extract()
                .path("id");

        // BR25_requesterCannotApprove: Kế toán không có quyền duyệt (403); ràng buộc DB cũng chặn decided_by =
        // created_by
        as(accountant)
                .body(Map.of("version", 0))
                .post("/api/v1/settlement/reopen-requests/" + reopenReqId + "/approve")
                .then()
                .statusCode(403);

        assertThatThrownBy(() ->
                        jdbc.sql("""
                        update settlement.period_reopen_requests set decided_by = created_by where id = :id""").param("id", UUID.fromString(reopenReqId)).update())
                .isInstanceOf(DataAccessException.class);

        // Ban giám đốc duyệt mở lại -> OPEN và mở khoá đơn/chuyến
        as(director)
                .body(Map.of("version", 0, "decisionNote", "Đồng ý mở lại"))
                .post("/api/v1/settlement/reopen-requests/" + reopenReqId + "/approve")
                .then()
                .statusCode(200)
                .body("status", equalTo("APPROVED"));

        await().atMost(Duration.ofSeconds(15))
                .until(() -> jdbc.sql("select cardinality(locked_period_ids) from dispatch.trips where id = :id")
                                .param("id", UUID.fromString(tripId))
                                .query(Integer.class)
                                .single()
                        == 0);

        // Sửa số liệu chuyến dưới ngưỡng (200 -> 208) -> dòng bảng kê mang cờ edited
        as(dispatcher)
                .body(Map.of(
                        "field",
                        "ODOMETER_END",
                        "newValue",
                        "208.0",
                        "reasonCode",
                        "ODOMETER_MISREAD",
                        "reasonText",
                        "Đọc nhầm đồng hồ"))
                .post("/api/v1/trips/" + tripId + "/corrections")
                .then()
                .statusCode(201);

        await().atMost(Duration.ofSeconds(15))
                .until(() -> jdbc.sql(
                                "select 'edited' = any(flags) from settlement.statement_lines where order_id = :id")
                        .param("id", UUID.fromString(orderId))
                        .query(Boolean.class)
                        .single());

        // BR25_reopenAndCloseCreatesNextVersion & BR25_oldVersionUnchanged
        long openVersion = jdbc.sql("select version from settlement.settlement_periods where id = :id")
                .param("id", periodId)
                .query(Long.class)
                .single();

        as(accountant)
                .body(Map.of("version", openVersion))
                .post("/api/v1/settlement/periods/" + periodId + "/close")
                .then()
                .statusCode(200)
                .body("period.currentVersion", equalTo(2))
                .body("version.versionNo", equalTo(2));

        // Phiên bản 1 giữ nguyên checksum cũ
        String v1ChecksumAfter =
                jdbc.sql("""
                        select checksum from settlement.statement_versions
                        where period_id = :p and version_no = 1""").param("p", periodId).query(String.class).single();
        assertThat(v1ChecksumAfter).isEqualTo(v1Checksum);

        // Xem danh sách phiên bản và so sánh phiên bản 1 với 2
        as(accountant)
                .get("/api/v1/settlement/periods/" + periodId + "/versions")
                .then()
                .statusCode(200)
                .body("size()", equalTo(2));

        as(accountant)
                .get("/api/v1/settlement/periods/" + periodId + "/versions/1/diff/2")
                .then()
                .statusCode(200)
                .body("changedCount", equalTo(1));
    }

    /** T-07, chốt trước: listener của settlement phải đợi khoá công ty nên lần duyệt không lọt vào phiên bản đang chốt. */
    @Test
    void BR24_T07_correctionApprovedWhileThePeriodClosesDoesNotChangeTheClosedLine() {
        var accountant = login("ACCOUNTANT");
        var pending = tripWithPendingCorrection();

        try (var parallel = new ConcurrentTransactions(jdbc, transactionManager)) {
            var closing = parallel.start(
                    actor(accountant), () -> closePeriod.handle(new ClosePeriodUseCase.Command(pending.periodId(), 0)));
            closing.awaitWorked();
            as(accountant)
                    .body(Map.of("version", 0))
                    .post("/api/v1/corrections/" + pending.correctionId() + "/approve")
                    .then()
                    .statusCode(200);
            // CorrectionApplied và BillableFactsRecorded
            awaitSettlementListenersWaiting(2);
            closing.commit();
        }

        awaitListeners(pending.tripId());
        assertLateCorrection(pending);
    }

    /** T-07, duyệt trước: lần duyệt đã qua kiểm tra khoá kỳ rồi kỳ mới chốt; số liệu mới tới sau phiên bản 1. */
    @Test
    void BR24_T07_periodClosedWhileACorrectionIsApprovedKeepsTheClosedLine() {
        var accountant = login("ACCOUNTANT");
        var pending = tripWithPendingCorrection();

        try (var parallel = new ConcurrentTransactions(jdbc, transactionManager)) {
            var approving = parallel.start(
                    actor(accountant),
                    () -> approveCorrection.handle(
                            new ApproveCorrectionUseCase.Command(pending.correctionId(), 0, null)));
            approving.awaitWorked();
            as(accountant)
                    .body(Map.of("version", 0))
                    .post("/api/v1/settlement/periods/" + pending.periodId() + "/close")
                    .then()
                    .statusCode(200);
            approving.commit();
        }

        awaitListeners(pending.tripId());
        assertLateCorrection(pending);
    }

    private record PendingCorrection(String orderId, UUID tripId, UUID periodId, UUID correctionId, long lineVersion) {}

    /** Chuyến 100 → 200 km đã lên bảng kê; đề nghị sửa thành 250 vượt ngưỡng nên chờ Kế toán duyệt (BR-22). */
    private PendingCorrection tripWithPendingCorrection() {
        var dispatcher = login("DISPATCHER");
        var billed = billedTrip(dispatcher);
        UUID tripId = billed.tripId();
        jdbc.sql("update dispatch.trips set odometer_start_km = 100.0, odometer_end_km = 200.0 where id = :id")
                .param("id", tripId)
                .update();
        String correctionId = as(dispatcher)
                .body(Map.of(
                        "field",
                        "ODOMETER_END",
                        "newValue",
                        "250.0",
                        "reasonCode",
                        "ODOMETER_MISREAD",
                        "reasonText",
                        "Đọc nhầm đồng hồ"))
                .post("/api/v1/trips/" + tripId + "/corrections")
                .then()
                .statusCode(201)
                .body("status", equalTo("PENDING_APPROVAL"))
                .extract()
                .path("id");
        return new PendingCorrection(
                billed.orderId(),
                tripId,
                billed.periodId(),
                UUID.fromString(correctionId),
                lineVersion(billed.orderId()));
    }

    /**
     * TC-401-I1: thay đổi sau khi chốt chỉ có một sai lệch đang mở dù tới nhiều lần; đã bỏ qua thì không mở lại, trừ khi kỳ
     * được chốt lần nữa (BR-24, Đ-68).
     */
    @Test
    void BR24_lateChangeOpensOneDiscrepancyUntilThePeriodIsClosedAgain() {
        var accountant = login("ACCOUNTANT");
        var director = login("DIRECTOR");
        var trip = tripWithPendingCorrection();
        closePeriod(accountant, trip.periodId());
        var facts = lastFacts(trip.tripId());

        var late = withKm(facts, 2, "150");
        publish(late);
        publish(late);
        publish(withKm(facts, 3, "150"));
        assertThat(discrepancies(trip)).containsExactly("OPEN v0 1 totalKm");
        publish(withKm(facts, 4, "160"));
        assertThat(discrepancies(trip)).containsExactly("OPEN v1 1 totalKm");

        // số liệu trở lại như lúc chốt: hết sai lệch
        publish(withKm(facts, 5, null));
        assertThat(discrepancies(trip)).containsExactly("RESOLVED v2 1 totalKm");

        publish(withKm(facts, 6, "150"));
        jdbc.sql("""
                        update settlement.period_discrepancies set status = 'IGNORED', resolved_at = now()
                        where period_id = :period and status = 'OPEN'""").param("period", trip.periodId()).update();
        publish(withKm(facts, 7, "150"));
        assertThat(discrepancies(trip)).containsExactly("RESOLVED v2 1 totalKm", "IGNORED v0 1 totalKm");

        publish(withKm(facts, 8, null));
        reopenPeriod(accountant, director, trip.periodId());
        closePeriod(accountant, trip.periodId());
        publish(withKm(facts, 9, "150"));
        assertThat(discrepancies(trip))
                .containsExactly("RESOLVED v2 1 totalKm", "IGNORED v0 1 totalKm", "OPEN v0 2 totalKm");
    }

    /** Trạng thái, version, phiên bản kỳ và các trường của từng sai lệch, theo thứ tự phát hiện. */
    private List<String> discrepancies(PendingCorrection trip) {
        return jdbc.sql("""
                        select status || ' v' || version || ' ' || period_version || ' '
                               || (select string_agg(c->>'field', ',') from jsonb_array_elements(changed_fields) c)
                        from settlement.period_discrepancies where order_id = :order order by detected_at, id""")
                .param("order", UUID.fromString(trip.orderId()))
                .query(String.class)
                .list();
    }

    /** Số liệu mới có ở chuyến và dữ kiện; dòng đang làm việc và phiên bản 1 giữ nguyên và bằng nhau. */
    private void assertLateCorrection(PendingCorrection pending) {
        assertThat(jdbc.sql("""
                                select value_numeric from execution.billable_facts
                                where trip_id = :trip and fact_type = 'TOTAL_KM' and order_id is null""")
                        .param("trip", pending.tripId())
                        .query(BigDecimal.class)
                        .single())
                .isEqualByComparingTo("150");
        assertThat(lineVersion(pending.orderId())).isEqualTo(pending.lineVersion());
        assertThat(jdbc.sql("""
                                select l.data = v.line->'data'
                                from settlement.statement_lines l
                                join (select period_id, jsonb_array_elements(lines) line
                                      from settlement.statement_versions where version_no = 1) v
                                  on v.period_id = l.period_id and v.line->>'orderId' = l.order_id::text
                                where l.order_id = :order""")
                        .param("order", UUID.fromString(pending.orderId()))
                        .query(Boolean.class)
                        .single())
                .isTrue();
        assertThat(discrepancies(pending))
                .singleElement()
                .asString()
                .startsWith("OPEN v")
                .contains("totalKm");
    }

    private Actor actor(Session accountant) {
        return new Actor(accountant.userId(), company(), Set.of("ACCOUNTANT"));
    }

    private void awaitSettlementListenersWaiting(int count) {
        await().atMost(Duration.ofSeconds(8))
                .until(() -> jdbc.sql("""
                                select count(*) from pg_locks
                                where locktype = 'advisory' and not granted
                                  and ((classid::bigint << 32) | objid::bigint) = hashtextextended(:key, 0)""")
                                .param("key", "settlement:" + company())
                                .query(Integer.class)
                                .single()
                        == count);
    }
}
