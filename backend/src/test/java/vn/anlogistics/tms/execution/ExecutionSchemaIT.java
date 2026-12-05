package vn.anlogistics.tms.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import vn.anlogistics.tms.IntegrationTestBase;

class ExecutionSchemaIT extends IntegrationTestBase {

    @Autowired
    JdbcClient jdbc;

    @Test
    void driverEventsRejectsUpdateAndDelete() {
        var companyId = jdbc.sql("select id from shared.companies where code = 'ANL'")
                .query(UUID.class)
                .single();
        var eventId = UUID.randomUUID();
        var now = Instant.parse("2026-12-05T00:00:00Z");

        jdbc.sql("""
                        insert into execution.driver_events (
                            id, company_id, type, device_time, server_time, source, result
                        ) values (:id, :companyId, 'SHIFT_ENDED', :now, :now, 'DRIVER_APP', 'APPLIED')
                        """)
                .param("id", eventId)
                .param("companyId", companyId)
                .param("now", Timestamp.from(now))
                .update();

        assertThatThrownBy(() -> jdbc.sql("update execution.driver_events set result = 'CONFLICT' where id = :id")
                        .param("id", eventId)
                        .update())
                .isInstanceOf(DataAccessException.class);

        assertThatThrownBy(() -> jdbc.sql("delete from execution.driver_events where id = :id")
                        .param("id", eventId)
                        .update())
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void nextMonthEventLocationPartitionAlreadyExists() {
        var nextMonth = YearMonth.now(ZoneOffset.UTC).plusMonths(1);
        var partitionName = String.format("event_locations_y%04dm%02d", nextMonth.getYear(), nextMonth.getMonthValue());
        var regclass = jdbc.sql("select to_regclass(:name)::text")
                .param("name", "execution." + partitionName)
                .query(String.class)
                .optional();
        assertThat(regclass).isPresent();
    }
}
