package vn.anlogistics.tms.identity.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import vn.anlogistics.tms.IntegrationTestBase;

/** P17-T01a: phiên theo thiết bị không hoạt động quá 90 ngày bị dọn lúc 03:00 (tab 3, Đ-09). */
class UserSessionCleanupIT extends IntegrationTestBase {

    static final Instant NOW = Instant.parse("2026-12-13T20:00:00Z");

    @Autowired
    JdbcClient jdbc;

    @Test
    void P17_cleansUserSessionsOlder90d() {
        UUID company = UUID.randomUUID();
        UUID user = UUID.randomUUID();
        jdbc.sql("insert into identity.users (id, company_id, phone, full_name, password_hash)"
                        + " values (?, ?, ?, 'Kiểm thử', 'x')")
                .params(user, company, "+8490" + user.toString().substring(0, 8))
                .update();
        insert("p17-old", company, user, NOW.minusSeconds(91L * 86400));
        insert("p17-fresh", company, user, NOW.minusSeconds(89L * 86400));

        new UserSessionCleanupJob(jdbc, Clock.fixed(NOW, ZoneOffset.UTC)).cleanup();

        assertThat(exists("p17-old")).isFalse();
        assertThat(exists("p17-fresh")).isTrue();
    }

    private void insert(String id, UUID company, UUID user, Instant lastSeen) {
        jdbc.sql("insert into identity.user_sessions (session_primary_id, company_id, user_id, client, last_seen_at)"
                        + " values (?, ?, ?, 'WEB', ?)")
                .params(id, company, user, Timestamp.from(lastSeen))
                .update();
    }

    private boolean exists(String id) {
        return jdbc.sql("select count(*) from identity.user_sessions where session_primary_id = ?")
                        .param(id)
                        .query(Long.class)
                        .single()
                > 0;
    }
}
