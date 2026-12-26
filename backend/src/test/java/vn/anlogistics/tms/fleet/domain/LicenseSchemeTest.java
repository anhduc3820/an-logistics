package vn.anlogistics.tms.fleet.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

class LicenseSchemeTest {

    @Test
    void BUG010_knowsStatutoryClassesIncludingNonTruckOnes() {
        assertThat(LicenseScheme.LAW_2024.unknown(List.of("A1", "B", "C1", "CE", "DE")))
                .isEmpty();
        assertThat(LicenseScheme.LEGACY_2017.unknown(List.of("A2", "B2", "C", "FC")))
                .isEmpty();
    }

    @Test
    void BUG010_reportsClassesOutsideTheScheme() {
        assertThat(LicenseScheme.LAW_2024.unknown(List.of("C1", "ZZ9", "B2"))).containsExactly("ZZ9", "B2");
        assertThat(LicenseScheme.LEGACY_2017.unknown(List.of("C1E"))).containsExactly("C1E");
    }

    /** Hạng nào có quy tắc phân công thì phải nhập được. */
    @Test
    void BUG010_everyClassWithAnAssignmentRuleIsAccepted() throws IOException {
        var sql = new ClassPathResource("db/migration/R__fleet_license_class_rules.sql")
                .getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        var rows = Pattern.compile("\\('([A-Z0-9]+)',\\s*'(LAW_2024|LEGACY_2017)'")
                .matcher(sql)
                .results()
                .toList();
        assertThat(rows).isNotEmpty();
        for (var row : rows) {
            assertThat(LicenseScheme.valueOf(row.group(2)).unknown(List.of(row.group(1))))
                    .isEmpty();
        }
    }
}
