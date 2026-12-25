package vn.anlogistics.tms.execution;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import vn.anlogistics.tms.TripScenario;

/** Lô gửi trễ vẫn cho đúng giờ ca (BR-27, Đ-73) trên PostGIS thật. */
class ShiftEndIT extends TripScenario {

    @Autowired
    private JdbcClient jdbc;

    /** TC-115-U1 trên dữ liệu thật: thao tác trước đó cùng lô không đẩy giờ kết thúc tới lúc có sóng. */
    @Test
    void BR27_offlineBatchEndsTheShiftWhenTheDriverPressed() {
        var driver = driver();
        UUID shift = UUID.randomUUID();
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        jdbc.sql("""
                        insert into execution.shifts (id, company_id, driver_user_id, started_at, last_activity_at)
                        values (:id, :company, :user, :start, :start)""")
                .param("id", shift)
                .param("company", company())
                .param("user", driver.session().userId())
                .param("start", Timestamp.from(now.minus(Duration.ofHours(6))))
                .update();
        Instant ended = now.minus(Duration.ofHours(3));

        as(driver.session())
                .body(Map.of(
                        "deviceId",
                        UUID.randomUUID(),
                        "events",
                        List.of(event("SOS_RAISED", ended.minus(Duration.ofMinutes(10))), event("SHIFT_ENDED", ended))))
                .post("/api/v1/driver/events:batch")
                .then()
                .statusCode(200);

        var row = jdbc.sql("select ended_at, last_activity_at, updated_at from execution.shifts where id = :id")
                .param("id", shift)
                .query((rs, i) -> List.of(
                        rs.getTimestamp(1).toInstant(),
                        rs.getTimestamp(2).toInstant(),
                        rs.getTimestamp(3).toInstant()))
                .single();
        assertThat(row.get(0)).isEqualTo(ended);
        assertThat(row.get(1)).isEqualTo(ended.minus(Duration.ofMinutes(10)));
        assertThat(row.get(2)).isAfterOrEqualTo(now);
    }

    private static Map<String, Object> event(String type, Instant at) {
        return Map.of("eventId", UUID.randomUUID(), "type", type, "deviceTime", at.toString(), "payload", Map.of());
    }
}
