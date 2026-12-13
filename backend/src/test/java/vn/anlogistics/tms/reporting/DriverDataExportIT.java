package vn.anlogistics.tms.reporting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.anlogistics.tms.TripScenario;
import vn.anlogistics.tms.shared.FileStorage;

/** P17-T02: xuất dữ liệu một tài xế (tab 7 § Dữ liệu cá nhân, DRIVER_DATA_ZIP, PERSONAL_DATA_EXPORTED). */
class DriverDataExportIT extends TripScenario {

    @Autowired
    FileStorage storage;

    private UUID userOf(UUID driverId) {
        return jdbc.sql("select user_id from fleet.drivers where id = ?")
                .param(driverId)
                .query(UUID.class)
                .single();
    }

    private void phonePoint(UUID driverUserId, double lon, double lat) {
        jdbc.sql("insert into tracking.location_points (company_id, driver_id, source, recorded_at, geo)"
                        + " values (?, ?, 'PHONE', ?, ST_SetSRID(ST_MakePoint(?, ?), 4326)::geography)")
                .params(company(), driverUserId, Timestamp.from(Instant.now()), lon, lat)
                .update();
    }

    private Map<String, String> unzip(String jobId) throws Exception {
        String key = jdbc.sql("select s3_key from shared.export_jobs where id = ?::uuid")
                .param(jobId)
                .query(String.class)
                .single();
        var files = new HashMap<String, String>();
        try (var zip =
                new ZipInputStream(new ByteArrayInputStream(storage.getObject(FileStorage.Bucket.EXPORTS, key)))) {
            for (var e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) {
                files.put(e.getName(), new String(zip.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        return files;
    }

    @Test
    void P17_exportsDriverDataZip() throws Exception {
        var data = new ReportingSamples(jdbc, company());
        UUID driver = data.driver("Tài xế xuất dữ liệu");
        UUID other = data.driver("Tài xế khác");
        phonePoint(userOf(driver), 106.7, 10.8);
        phonePoint(userOf(other), 105.1, 20.1);

        String jobId = as(login("ADMIN"))
                .post("/api/v1/drivers/" + driver + "/data-export")
                .then()
                .statusCode(200)
                .body("status", equalTo("DONE"))
                .extract()
                .path("jobId");

        var files = unzip(jobId);
        assertThat(files.keySet())
                .containsExactlyInAnyOrder("ho-so.csv", "giay-to.csv", "chuyen.csv", "vi-tri.csv", "dong-y.csv");
        assertThat(files.get("ho-so.csv")).contains("Tài xế xuất dữ liệu");
        assertThat(files.get("vi-tri.csv")).contains("10.8").contains("106.7");
    }

    @Test
    void P17_zipExcludesOtherDrivers() throws Exception {
        var data = new ReportingSamples(jdbc, company());
        UUID driver = data.driver("Tài xế A");
        UUID other = data.driver("Tài xế B");
        phonePoint(userOf(other), 105.123, 20.456);

        String jobId = as(login("ADMIN"))
                .post("/api/v1/drivers/" + driver + "/data-export")
                .then()
                .statusCode(200)
                .extract()
                .path("jobId");

        var files = unzip(jobId);
        assertThat(files.get("ho-so.csv")).doesNotContain("Tài xế B");
        assertThat(files.get("vi-tri.csv")).doesNotContain("105.123");
    }

    @Test
    void P17_exportWritesPersonalDataExportedAudit() {
        var data = new ReportingSamples(jdbc, company());
        UUID driver = data.driver("Tài xế nhật ký");

        as(login("ADMIN"))
                .post("/api/v1/drivers/" + driver + "/data-export")
                .then()
                .statusCode(200);

        assertThat(jdbc.sql("select count(*) from audit.audit_log where action = 'PERSONAL_DATA_EXPORTED'"
                                + " and entity_type = 'Driver' and entity_id = ?")
                        .param(driver)
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
    }

    @Test
    void P17_onlyAdminMayExport() {
        var data = new ReportingSamples(jdbc, company());
        UUID driver = data.driver("Tài xế quyền");

        for (String role : new String[] {"DISPATCHER", "ACCOUNTANT", "DIRECTOR", "DRIVER"}) {
            as(login(role))
                    .post("/api/v1/drivers/" + driver + "/data-export")
                    .then()
                    .statusCode(403);
        }
    }

    @Test
    void P17_unknownDriverIsNotFound() {
        as(login("ADMIN"))
                .post("/api/v1/drivers/" + UUID.randomUUID() + "/data-export")
                .then()
                .statusCode(404);
    }
}
