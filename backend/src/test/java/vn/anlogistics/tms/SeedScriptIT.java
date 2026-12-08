package vn.anlogistics.tms;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.Instant;
import java.util.UUID;
import java.util.regex.Pattern;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.anlogistics.tms.dispatch.DispatchApi;

/** `ops/seed/seed.sql` chạy được trên lược đồ hiện tại, chạy lại không trùng và dựng được chuyến demo. */
class SeedScriptIT extends IntegrationTestBase {

    @Autowired
    JdbcClient jdbc;

    @Autowired
    DataSource dataSource;

    @Autowired
    PlatformTransactionManager transactions;

    @Autowired
    DispatchApi dispatch;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Test
    void demoPasswordHashInRunScriptMatchesTheDocumentedPassword() throws IOException {
        var matcher = Pattern.compile("DEMO_PASSWORD_HASH:-([^}]*)[}]")
                .matcher(Files.readString(Path.of("..", "ops", "seed", "run.sh")));
        assertThat(matcher.find()).isTrue();
        // run.sh viết \$ để shell không hiểu là biến
        String hash = matcher.group(1).replace("\\", "");

        assertThat(passwordEncoder.matches("AnLog!2026#Demo", hash)).isTrue();
    }

    @Test
    void seedRunsTwiceAndGivesTheDemoDriverOneDispatchedTrip() throws IOException {
        // psql thay biến và quản lý giao dịch; ở đây tự thay, rồi rollback để không làm bẩn dữ liệu kiểm thử khác
        String script = Files.readString(Path.of("..", "ops", "seed", "seed.sql"))
                .replace(":'demo_password_hash'", "'khong-dung-de-dang-nhap'")
                .replaceAll("(?m)^(begin|commit);\\s*$", "");

        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            status.setRollbackOnly();
            // Một lần chạy là đủ vai trò
            run(script);
            assertThat(jdbc.sql("""
                            select count(*) from identity.casbin_rule r
                            join identity.users u on u.id::text = r.v0
                            where r.ptype = 'g' and r.v1 = 'DRIVER' and u.phone = '+84900000005'
                            """).query(Long.class).single()).isEqualTo(1);
            run(script);

            var driver = jdbc.sql("select company_id, id from identity.users where phone = '+84900000005'")
                    .query((rs, n) -> new UUID[] {rs.getObject(1, UUID.class), rs.getObject(2, UUID.class)})
                    .single();
            var page = dispatch.driverTrips(driver[0], driver[1], null, Instant.EPOCH);

            assertThat(page.trips())
                    .filteredOn(trip -> trip.code().equals("CX-DEMO-0001"))
                    .singleElement()
                    .satisfies(trip -> {
                        assertThat(trip.status()).isEqualTo("DISPATCHED");
                        assertThat(trip.vehiclePlate()).isNotBlank();
                        assertThat(trip.operator().transportLicenseNo()).isNotBlank();
                        assertThat(trip.stops())
                                .hasSize(2)
                                .allSatisfy(stop -> assertThat(stop.tasks()).hasSize(1));
                    });
        });
    }

    private void run(String script) {
        var connection = DataSourceUtils.getConnection(dataSource);
        try (var statement = connection.createStatement()) {
            statement.execute(script);
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        } finally {
            DataSourceUtils.releaseConnection(connection, dataSource);
        }
    }
}
