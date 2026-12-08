package vn.anlogistics.tms.fleet.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.anlogistics.tms.TripScenario;

/** Nhắc hạn giấy tờ (FLM-01, BR-21) trên PostGIS thật. */
class DocumentReminderIT extends TripScenario {

    @Autowired
    DocumentReminderJob job;

    /** ShedLock giữ khoá một lúc sau mỗi lần chạy nên xoá khoá trước mỗi ca. */
    @BeforeEach
    void releaseJobLock() {
        jdbc.sql("update shared.shedlock set lock_until = timestamp '2000-01-01' where name = 'fleet.documentReminder'")
                .update();
    }

    @Test
    void BR21_remindsDispatcherAndDriverOnce() {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        expireLicense(driver.driverId(), today().plusDays(10));

        job.remind();
        job.remind();

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertThat(notifications(dispatcher.userId(), driver.driverId())).containsExactly("DOCUMENT_EXPIRING");
            assertThat(notifications(driver.session().userId(), driver.driverId()))
                    .containsExactly("DOCUMENT_EXPIRING");
        });
        as(dispatcher)
                .get("/api/v1/fleet/expiring-documents")
                .then()
                .statusCode(200)
                .body("find { it.ownerId == '" + driver.driverId() + "' }.daysLeft", equalTo(10));
    }

    @Test
    void BR21_changingExpiryResetsTheReminder() {
        var admin = login("ADMIN");
        UUID vehicle = vehicle();
        UUID document = jdbc.sql(
                        "select id from fleet.compliance_documents where owner_id = :id and doc_type = 'INSPECTION'")
                .param("id", vehicle)
                .query(UUID.class)
                .single();
        jdbc.sql("update fleet.compliance_documents set last_reminder_days = 7 where id = :id")
                .param("id", document)
                .update();

        as(admin)
                .body(java.util.Map.of("expiresOn", "2098-01-01", "archived", false, "version", 0))
                .put("/api/v1/vehicles/" + vehicle + "/documents/" + document)
                .then()
                .statusCode(200);

        assertThat(jdbc.sql("select count(*) from fleet.compliance_documents"
                                + " where id = :id and last_reminder_days is null")
                        .param("id", document)
                        .query(Long.class)
                        .single())
                .isOne();
    }

    @Test
    void BR21_expiredDocumentIsListedAndBlocksAssignment() {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        expireLicense(driver.driverId(), today().minusDays(1));
        String trip = createTrip(dispatcher, order(dispatcher, customer()));

        as(dispatcher)
                .get("/api/v1/fleet/expiring-documents")
                .then()
                .statusCode(200)
                .body("ownerId", hasItem(driver.driverId().toString()));
        as(dispatcher)
                .get("/api/v1/trips/" + trip + "/eligible-drivers?vehicleId=" + vehicle())
                .then()
                .statusCode(200)
                .body("find { it.driverId == '" + driver.driverId() + "' }.reasons", hasItem("LICENSE_EXPIRED"));
    }

    @Test
    void BR21_expiredVehicleInspectionRemovesVehicleAndNotifies() {
        var dispatcher = login("DISPATCHER");
        UUID vehicle = vehicle();
        jdbc.sql("update fleet.compliance_documents set expires_on = :day"
                        + " where owner_id = :id and doc_type = 'INSPECTION'")
                .param("day", today().minusDays(1))
                .param("id", vehicle)
                .update();
        String trip = createTrip(dispatcher, order(dispatcher, customer()));

        job.remind();

        as(dispatcher)
                .get("/api/v1/trips/" + trip + "/eligible-vehicles")
                .then()
                .statusCode(200)
                .body("find { it.vehicleId == '" + vehicle + "' }.reasons", hasItem("DOCUMENT_EXPIRED"));
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() ->
                        assertThat(notifications(dispatcher.userId(), vehicle)).containsExactly("DOCUMENT_EXPIRED"));
    }

    private static LocalDate today() {
        return LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
    }

    private void expireLicense(UUID driverId, LocalDate day) {
        jdbc.sql("update fleet.compliance_documents set expires_on = :day where owner_id = :id")
                .param("day", day)
                .param("id", driverId)
                .update();
    }

    private List<String> notifications(UUID userId, UUID refId) {
        return jdbc.sql("select type from notification.notifications where user_id = :user and ref_id = :ref")
                .param("user", userId)
                .param("ref", refId)
                .query(String.class)
                .list();
    }
}
