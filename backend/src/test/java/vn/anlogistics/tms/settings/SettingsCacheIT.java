package vn.anlogistics.tms.settings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.context.SecurityContextHolder;
import vn.anlogistics.tms.IntegrationTestBase;
import vn.anlogistics.tms.identity.TestAccounts;
import vn.anlogistics.tms.identity.infrastructure.PolicyReloader;
import vn.anlogistics.tms.settings.application.UpdateSettingsUseCase;
import vn.anlogistics.tms.shared.CacheKeys;

/** Kiểm thử tích hợp 22 khoá cài đặt, 11 nhóm lý do và làm mới cache Redis sau commit (PLT-05, P04-T04). */
class SettingsCacheIT extends IntegrationTestBase {

    @Autowired
    JdbcClient jdbc;

    @Autowired
    PolicyReloader reloader;

    @Autowired
    SettingsApi settingsApi;

    @Autowired
    UpdateSettingsUseCase updateSettings;

    @Autowired
    RedisConnectionFactory redis;

    @Value("${tms.env}")
    String env;

    @Test
    void seededDefaultsMatchD12AndUpdateEvictsCache() {
        var company = jdbc.sql("select id from shared.companies where code = 'ANL'")
                .query(UUID.class)
                .single();
        long settingCount = jdbc.sql("select count(*) from settings.settings where company_id = :c")
                .param("c", company)
                .query(Long.class)
                .single();
        long reasonGroups = jdbc.sql(
                        "select count(distinct group_code) from settings.reason_codes where company_id = :c")
                .param("c", company)
                .query(Long.class)
                .single();
        assertThat(settingCount).isEqualTo(22);
        assertThat(reasonGroups).isEqualTo(11);

        assertThat(settingsApi.get(company, SettingKey.GEOFENCE_DEFAULT_RADIUS_M))
                .isEqualTo(200);
        var redisKey = CacheKeys.prefix(env, "settings")
                + CacheKeys.company(company, SettingKey.GEOFENCE_DEFAULT_RADIUS_M.key());
        await().atMost(Duration.ofSeconds(5)).until(() -> redisHasKey(redisKey));

        var admin = TestAccounts.create(jdbc, reloader, company, "ADMIN");
        TestAccounts.login(admin, company, "ADMIN");
        try {
            updateSettings.handle(Map.of("geofence.default_radius_m", 350));
            await().atMost(Duration.ofSeconds(5))
                    .untilAsserted(() -> assertThat(settingsApi.get(company, SettingKey.GEOFENCE_DEFAULT_RADIUS_M))
                            .isEqualTo(350));
            updateSettings.handle(Map.of("geofence.default_radius_m", 200));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private boolean redisHasKey(String key) {
        try (var connection = redis.getConnection()) {
            return Boolean.TRUE.equals(connection.keyCommands().exists(key.getBytes(StandardCharsets.UTF_8)));
        }
    }
}
