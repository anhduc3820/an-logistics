package vn.anlogistics.tms.fleet.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class LicenseClassMatcherTest {

    private static final LocalDate TRIP_DATE = LocalDate.of(2026, 6, 15);
    private static final LocalDate VALID_UNTIL = LocalDate.of(2030, 1, 1);

    private static final List<LicenseClassRule> RULES = List.of(
            new LicenseClassRule(
                    "B",
                    LicenseScheme.LAW_2024,
                    "TRUCK",
                    WeightBasis.GROSS,
                    null,
                    bd(3500),
                    null,
                    false,
                    "Luật 36/2024/QH15, Điều 57",
                    LocalDate.of(2025, 1, 1),
                    null),
            new LicenseClassRule(
                    "C1",
                    LicenseScheme.LAW_2024,
                    "TRUCK",
                    WeightBasis.GROSS,
                    null,
                    bd(7500),
                    null,
                    false,
                    "Luật 36/2024/QH15, Điều 57",
                    LocalDate.of(2025, 1, 1),
                    null),
            new LicenseClassRule(
                    "C",
                    LicenseScheme.LAW_2024,
                    "TRUCK",
                    WeightBasis.GROSS,
                    null,
                    null,
                    null,
                    false,
                    "Luật 36/2024/QH15, Điều 57",
                    LocalDate.of(2025, 1, 1),
                    null),
            new LicenseClassRule(
                    "CE",
                    LicenseScheme.LAW_2024,
                    "TRACTOR",
                    WeightBasis.GROSS,
                    null,
                    null,
                    bd(100000),
                    true,
                    "Luật 36/2024/QH15, Điều 57",
                    LocalDate.of(2025, 1, 1),
                    null),
            new LicenseClassRule(
                    "B2",
                    LicenseScheme.LEGACY_2017,
                    "TRUCK",
                    WeightBasis.PAYLOAD,
                    null,
                    bd(3500),
                    null,
                    false,
                    "Luật 36/2024/QH15, Điều 89",
                    LocalDate.of(2017, 1, 1),
                    null),
            new LicenseClassRule(
                    "C",
                    LicenseScheme.LEGACY_2017,
                    "TRUCK",
                    WeightBasis.PAYLOAD,
                    null,
                    null,
                    null,
                    false,
                    "Luật 36/2024/QH15, Điều 89",
                    LocalDate.of(2017, 1, 1),
                    null),
            new LicenseClassRule(
                    "FC",
                    LicenseScheme.LEGACY_2017,
                    "TRACTOR",
                    WeightBasis.PAYLOAD,
                    null,
                    null,
                    bd(100000),
                    true,
                    "Luật 36/2024/QH15, Điều 89",
                    LocalDate.of(2017, 1, 1),
                    null));

    @Test
    void BR08_licenseMatchesByGrossWeightFor2024Classes() {
        // Xe tải tải trọng 2.400 kg nhưng khối lượng toàn bộ 4.995 kg -> bằng B (≤ 3.500 kg toàn bộ) bị chặn, C1 đạt.
        var truck = new LicenseClassMatcher.VehicleSpec("TRUCK", bd(2400), bd(4995));

        var classB = new LicenseClassMatcher.DriverLicense(LicenseScheme.LAW_2024, List.of("B"), VALID_UNTIL);
        var failResult = LicenseClassMatcher.evaluate(truck, null, List.of(classB), TRIP_DATE, TRIP_DATE, RULES);
        assertThat(failResult.eligible()).isFalse();
        assertThat(failResult.reasonCode()).isEqualTo("LICENSE_CLASS_MISMATCH");

        var classC1 = new LicenseClassMatcher.DriverLicense(LicenseScheme.LAW_2024, List.of("C1"), VALID_UNTIL);
        var passResult = LicenseClassMatcher.evaluate(truck, null, List.of(classC1), TRIP_DATE, TRIP_DATE, RULES);
        assertThat(passResult.eligible()).isTrue();
        assertThat(passResult.matchedClass()).isEqualTo("C1");
    }

    @Test
    void BR08_licenseMatchesByPayloadForLegacyClasses() {
        // Cùng xe đó (tải trọng 2.400 kg ≤ 3.500 kg, toàn bộ 4.995 kg) -> bằng B2 cũ (xét trọng tải) vẫn đạt;
        // xe tải trọng 5.000 kg -> bằng B2 cũ bị chặn, bằng C cũ đạt.
        var lightTruck = new LicenseClassMatcher.VehicleSpec("TRUCK", bd(2400), bd(4995));
        var heavyTruck = new LicenseClassMatcher.VehicleSpec("TRUCK", bd(5000), bd(9500));
        var classB2 = new LicenseClassMatcher.DriverLicense(LicenseScheme.LEGACY_2017, List.of("B2"), VALID_UNTIL);
        var classC = new LicenseClassMatcher.DriverLicense(LicenseScheme.LEGACY_2017, List.of("C"), VALID_UNTIL);

        assertThat(LicenseClassMatcher.evaluate(lightTruck, null, List.of(classB2), TRIP_DATE, TRIP_DATE, RULES)
                        .eligible())
                .isTrue();
        var failHeavy = LicenseClassMatcher.evaluate(heavyTruck, null, List.of(classB2), TRIP_DATE, TRIP_DATE, RULES);
        assertThat(failHeavy.eligible()).isFalse();
        assertThat(failHeavy.reasonCode()).isEqualTo("LICENSE_CLASS_MISMATCH");
        assertThat(LicenseClassMatcher.evaluate(heavyTruck, null, List.of(classC), TRIP_DATE, TRIP_DATE, RULES)
                        .eligible())
                .isTrue();
    }

    @Test
    void BR08_blocksMissingVehicleWeight() {
        // Xe thiếu khối lượng toàn bộ -> quy tắc LAW_2024 chặn với MISSING_VEHICLE_WEIGHT.
        var missingGross = new LicenseClassMatcher.VehicleSpec("TRUCK", bd(2400), null);
        var classC1 = new LicenseClassMatcher.DriverLicense(LicenseScheme.LAW_2024, List.of("C1"), VALID_UNTIL);

        var res = LicenseClassMatcher.evaluate(missingGross, null, List.of(classC1), TRIP_DATE, TRIP_DATE, RULES);
        assertThat(res.eligible()).isFalse();
        assertThat(res.reasonCode()).isEqualTo("MISSING_VEHICLE_WEIGHT");
    }

    @Test
    void BR08_trailerRequiresTowingClass() {
        var tractor = new LicenseClassMatcher.VehicleSpec("TRACTOR", null, bd(18000));
        var semiTrailer = new LicenseClassMatcher.TrailerSpec(true, bd(32000));
        var classC = new LicenseClassMatcher.DriverLicense(LicenseScheme.LAW_2024, List.of("C"), VALID_UNTIL);
        var classCE = new LicenseClassMatcher.DriverLicense(LicenseScheme.LAW_2024, List.of("CE"), VALID_UNTIL);
        var classFC = new LicenseClassMatcher.DriverLicense(LicenseScheme.LEGACY_2017, List.of("FC"), VALID_UNTIL);

        var fail = LicenseClassMatcher.evaluate(tractor, semiTrailer, List.of(classC), TRIP_DATE, TRIP_DATE, RULES);
        assertThat(fail.eligible()).isFalse();
        assertThat(fail.reasonCode()).isEqualTo("LICENSE_CLASS_MISMATCH");

        assertThat(LicenseClassMatcher.evaluate(tractor, semiTrailer, List.of(classCE), TRIP_DATE, TRIP_DATE, RULES)
                        .eligible())
                .isTrue();
        assertThat(LicenseClassMatcher.evaluate(tractor, semiTrailer, List.of(classFC), TRIP_DATE, TRIP_DATE, RULES)
                        .eligible())
                .isTrue();

        // Xe tải kéo rơ-moóc > 750 kg cũng bị chặn nếu chỉ có bằng C (không kéo)
        var truck = new LicenseClassMatcher.VehicleSpec("TRUCK", bd(5000), bd(10000));
        var heavyTrailer = new LicenseClassMatcher.TrailerSpec(false, bd(2000));
        var failTruckTrailer =
                LicenseClassMatcher.evaluate(truck, heavyTrailer, List.of(classC), TRIP_DATE, TRIP_DATE, RULES);
        assertThat(failTruckTrailer.eligible()).isFalse();
        assertThat(failTruckTrailer.reasonCode()).isEqualTo("LICENSE_CLASS_MISMATCH");
    }

    @Test
    void BR08_blocksExpiredLicenseAndComputesRequiredClasses() {
        var truck = new LicenseClassMatcher.VehicleSpec("TRUCK", bd(2400), bd(4995));
        var expired =
                new LicenseClassMatcher.DriverLicense(LicenseScheme.LAW_2024, List.of("C1"), TRIP_DATE.minusDays(1));
        var res = LicenseClassMatcher.evaluate(truck, null, List.of(expired), TRIP_DATE, TRIP_DATE, RULES);
        assertThat(res.eligible()).isFalse();
        assertThat(res.reasonCode()).isEqualTo("LICENSE_EXPIRED");

        var required = LicenseClassMatcher.requiredClassesFor(truck, null, TRIP_DATE, RULES);
        assertThat(required).contains("C1 (LAW_2024)", "C (LAW_2024)", "B2 (LEGACY_2017)", "C (LEGACY_2017)");
        assertThat(required).doesNotContain("B (LAW_2024)");
        assertThat(DriverStatus.values()).containsExactly(DriverStatus.ACTIVE, DriverStatus.SUSPENDED);
    }

    private static BigDecimal bd(long v) {
        return BigDecimal.valueOf(v);
    }
}
