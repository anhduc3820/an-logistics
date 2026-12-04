package vn.anlogistics.tms.shared.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Cấu hình cache Redis (ADR-20, báo cáo công nghệ § 2.7). */
class CacheConfigTest {

    record Rule(String code, BigDecimal maxKg) {}

    record CatalogEntry(UUID id, Instant updatedAt, List<Rule> rules, Map<String, Integer> counts) {}

    @Test
    void recordValuesRoundTripWithTheirTypes() {
        var serializer = CacheConfig.valueSerializer();
        var value = new CatalogEntry(
                UUID.randomUUID(),
                Instant.parse("2026-12-01T00:00:00Z"),
                List.of(new Rule("C1", new BigDecimal("7500.00"))),
                Map.of("a", 1));

        Object read = serializer.deserialize(serializer.serialize(value));

        assertThat(read).isInstanceOf(CatalogEntry.class).isEqualTo(value);
    }

    @Test
    void stringValuesRoundTrip() {
        var serializer = CacheConfig.valueSerializer();
        assertThat(serializer.deserialize(serializer.serialize("x"))).isEqualTo("x");
    }

    @Test
    void ttlFollowsTableOfSection27() {
        assertThat(CacheConfig.TTL)
                .containsExactlyInAnyOrderEntriesOf(Map.of(
                        "settings", Duration.ofMinutes(10),
                        "reason-codes", Duration.ofHours(1),
                        "license-class-rules", Duration.ofDays(1),
                        "vehicle-types", Duration.ofHours(1),
                        "compliance-doc-types", Duration.ofHours(1),
                        "customer-proof-rules", Duration.ofHours(1),
                        "geocode", Duration.ofHours(1)));
    }
}
