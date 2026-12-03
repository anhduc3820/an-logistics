package vn.anlogistics.tms.settings;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import vn.anlogistics.tms.IntegrationTestBase;
import vn.anlogistics.tms.identity.TestAccounts;
import vn.anlogistics.tms.identity.infrastructure.PolicyReloader;
import vn.anlogistics.tms.settings.application.UpdateSettingsUseCase;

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

        var admin = TestAccounts.create(jdbc, reloader, company, "ADMIN");
        TestAccounts.login(admin, company, "ADMIN");
        updateSettings.handle(Map.of("geofence.default_radius_m", 350));

        assertThat(settingsApi.get(company, SettingKey.GEOFENCE_DEFAULT_RADIUS_M))
                .isEqualTo(350);
    }
}
