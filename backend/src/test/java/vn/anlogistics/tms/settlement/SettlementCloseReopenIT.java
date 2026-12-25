package vn.anlogistics.tms.settlement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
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
import vn.anlogistics.tms.settlement.infrastructure.PeriodReadinessStore;
import vn.anlogistics.tms.shared.Actor;

/** P15-T03: chốt kỳ có phiên bản bất biến, khoá đơn/chuyến, mở lại kỳ và so sánh phiên bản (RPT-02, BR-24, BR-25). */
class SettlementCloseReopenIT extends LateChangeScenario {

    @Autowired
    ClosePeriodUseCase closePeriod;

    @Autowired
    PeriodReadinessStore readiness;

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
                .body(Map.of("version", 0, "acknowledgedWarnings", findings(accountant, periodId)))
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
                .body(Map.of("version", openVersion, "acknowledgedWarnings", findings(accountant, periodId)))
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
        var acknowledged = findings(accountant, pending.periodId());

        try (var parallel = new ConcurrentTransactions(jdbc, transactionManager)) {
            var closing = parallel.start(
                    actor(accountant),
                    () -> closePeriod.handle(new ClosePeriodUseCase.Command(pending.periodId(), 0, acknowledged)));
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
        var acknowledged = findings(accountant, pending.periodId());

        try (var parallel = new ConcurrentTransactions(jdbc, transactionManager)) {
            var approving = parallel.start(
                    actor(accountant),
                    () -> approveCorrection.handle(
                            new ApproveCorrectionUseCase.Command(pending.correctionId(), 0, null)));
            approving.awaitWorked();
            as(accountant)
                    .body(Map.of("version", 0, "acknowledgedWarnings", acknowledged))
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
        awaitListeners(UUID.fromString(correctionId));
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

    /** TC-404-I1, TC-405-I1: lần sửa chờ duyệt hiện trong báo cáo; chốt phải xác nhận và có nhật ký (BR-24, Đ-71). */
    @Test
    void BR24_closingListsUnfinishedWorkAndRecordsTheAcknowledgement() {
        var accountant = login("ACCOUNTANT");
        var pending = tripWithPendingCorrection();
        String close = "/api/v1/settlement/periods/" + pending.periodId() + "/close";

        as(accountant)
                .get("/api/v1/settlement/periods/" + pending.periodId() + "/readiness")
                .then()
                .statusCode(200)
                .body("findings.code", hasItems("PERIOD_NOT_ENDED", "CORRECTION_PENDING"))
                .body("findings.find { it.code == 'CORRECTION_PENDING' }.orders.orderId", hasItem(pending.orderId()));
        as(accountant)
                .body(Map.of("version", 0))
                .post(close)
                .then()
                .statusCode(409)
                .body("code", equalTo("WARNINGS_NOT_ACKNOWLEDGED"))
                .body("warnings.code", hasItem("CORRECTION_PENDING"));
        assertThat(periodRowVersion(pending.periodId())).isZero();

        closePeriod(accountant, pending.periodId());

        awaitListeners(pending.periodId());
        assertThat(jdbc.sql("""
                                select after::text from audit.audit_log
                                where action = 'PERIOD_WARNINGS_ACKNOWLEDGED' and entity_id = :id""")
                        .param("id", pending.periodId())
                        .query(String.class)
                        .single())
                .contains("CORRECTION_PENDING", "PERIOD_NOT_ENDED");
    }

    /** TC-404-I1: mỗi loại việc còn dở đọc đúng từ bảng của settlement và nêu đúng đơn (BR-24, Đ-71). */
    @Test
    void BR24_everyKindOfUnfinishedWorkIsFoundInTheData() {
        var accountant = login("ACCOUNTANT");
        var pending = tripWithPendingCorrection();
        UUID order = UUID.fromString(pending.orderId());
        readiness.addTripAnomaly(company(), pending.tripId(), "CLOCK_SKEW", Instant.now());
        readiness.saveOrderStatus(company(), order, "PLANNED", Instant.now().plusSeconds(60), Instant.now());
        jdbc.sql("update settlement.order_snapshots set trip_ids = trip_ids || :other where order_id = :id")
                .param("other", UUID.randomUUID())
                .param("id", order)
                .update();
        jdbc.sql("""
                        update settlement.statement_lines
                        set data = data || '{"factFlags": ["handled_by_missing"], "paperworkStatus": "NOT_COLLECTED"}'
                        where order_id = :id""").param("id", order).update();
        jdbc.sql("""
                        insert into settlement.period_discrepancies
                          (company_id, period_id, period_version, order_id, source_event_id, source_event_type,
                           changed_fields, line_checksum, detected_at)
                        values (:company, :period, 1, :id, :id, 'x', '[]', 'x', now())""")
                .param("company", company())
                .param("period", pending.periodId())
                .param("id", order)
                .update();

        var report = as(accountant)
                .get("/api/v1/settlement/periods/" + pending.periodId() + "/readiness")
                .then()
                .statusCode(200)
                .body(
                        "findings.code",
                        equalTo(List.of(
                                "PERIOD_NOT_ENDED",
                                "CORRECTION_PENDING",
                                "DISCREPANCY_OPEN",
                                "TRIP_NOT_COMPLETED",
                                "ORDER_NOT_FINAL",
                                "TRIP_DATA_ANOMALY",
                                "PAPERWORK_MISSING",
                                "HANDLED_BY_MISSING")));
        // mỗi loại theo đơn phải nêu được đơn để mở (T02-AC2)
        for (int i = 1; i < 8; i++) {
            report.body("findings[" + i + "].orders.orderId", equalTo(List.of(pending.orderId())));
        }
    }

    /** TC-405-I1: sự kiện của settlement còn kẹt thì không ai chốt được, kể cả khi xác nhận. */
    @Test
    void BR24_unprocessedEventBlocksClosing() {
        var accountant = login("ACCOUNTANT");
        var pending = tripWithPendingCorrection();
        UUID stuck = UUID.randomUUID();
        jdbc.sql("""
                        insert into shared.event_publication
                          (id, listener_id, event_type, serialized_event, publication_date, status, completion_attempts)
                        values (:id, 'vn.anlogistics.tms.settlement.application.KiemThu.on', 'x', '{}', now(), 'FAILED', 99)""").param("id", stuck).update();
        try {
            as(accountant)
                    .body(Map.of("version", 0, "acknowledgedWarnings", findings(accountant, pending.periodId())))
                    .post("/api/v1/settlement/periods/" + pending.periodId() + "/close")
                    .then()
                    .statusCode(422)
                    .body("code", equalTo("PERIOD_NOT_READY"))
                    .body("errors.code", hasItem("EVENTS_UNPROCESSED"));
        } finally {
            jdbc.sql("delete from shared.event_publication where id = :id")
                    .param("id", stuck)
                    .update();
        }
    }

    /** TC-403-I2: sau khi chốt, duyệt vẫn bị chặn nhưng từ chối được, và kỳ hết lần sửa chờ (BR-22, Đ-71). */
    @Test
    void BR22_pendingCorrectionCanBeRejectedAfterClosing() {
        var accountant = login("ACCOUNTANT");
        var pending = tripWithPendingCorrection();
        closePeriod(accountant, pending.periodId());
        awaitListeners(pending.periodId());

        as(accountant)
                .body(Map.of("version", 0))
                .post("/api/v1/corrections/" + pending.correctionId() + "/approve")
                .then()
                .statusCode(422)
                .body("code", equalTo("PERIOD_CLOSED"));
        as(accountant)
                .body(Map.of("version", 0, "decisionNote", "Kỳ đã chốt"))
                .post("/api/v1/corrections/" + pending.correctionId() + "/reject")
                .then()
                .statusCode(200)
                .body("status", equalTo("REJECTED"));
        awaitListeners(pending.correctionId());

        assertThat(findings(accountant, pending.periodId())).doesNotContain("CORRECTION_PENDING");
    }

    /** TC-403-I1: thứ tự sự kiện nào cũng ra trạng thái cuối. TC-407-U1: trạng thái đơn cũ không đè trạng thái mới. */
    @Test
    void BR24_readinessStateDoesNotDependOnTheOrderOfEvents() {
        for (String last : List.of("APPLIED", "REJECTED")) {
            UUID first = UUID.randomUUID();
            UUID second = UUID.randomUUID();
            saveCorrection(first, "PENDING");
            saveCorrection(first, last);
            saveCorrection(second, last);
            saveCorrection(second, "PENDING");
            assertThat(List.of(correctionState(first), correctionState(second))).containsOnly(last);
        }

        UUID order = UUID.randomUUID();
        var now = Instant.now();
        readiness.saveOrderStatus(company(), order, "PLANNED", now, now);
        readiness.saveOrderStatus(company(), order, "FAILED", now.minusSeconds(60), now);
        assertThat(jdbc.sql("select current_status from settlement.order_snapshots where order_id = :id")
                        .param("id", order)
                        .query(String.class)
                        .single())
                .isEqualTo("PLANNED");

        UUID trip = UUID.randomUUID();
        for (String code : List.of("CLOCK_SKEW", "CLOCK_SKEW", "OTHER")) {
            readiness.addTripAnomaly(company(), trip, code, now);
        }
        assertThat(jdbc.sql(
                                "select array_to_string(anomaly_codes, ',') from settlement.trip_snapshots where trip_id = :id")
                        .param("id", trip)
                        .query(String.class)
                        .single())
                .isEqualTo("CLOCK_SKEW,OTHER");
    }

    private void saveCorrection(UUID id, String state) {
        readiness.saveCorrectionState(
                company(), id, UUID.randomUUID(), "ODOMETER_END", Instant.now(), state, Instant.now());
    }

    private String correctionState(UUID id) {
        return jdbc.sql("select state from settlement.pending_corrections where correction_id = :id")
                .param("id", id)
                .query(String.class)
                .single();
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
