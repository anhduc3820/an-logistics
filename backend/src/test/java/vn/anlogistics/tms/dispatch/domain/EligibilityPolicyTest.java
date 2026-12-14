package vn.anlogistics.tms.dispatch.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

class EligibilityPolicyTest {

    private static final EligibilityPolicy.VehicleFacts TRUCK =
            new EligibilityPolicy.VehicleFacts(new BigDecimal("5000"), new BigDecimal("30"), 10, "BOX", true, true);

    @Test
    void BR07_allowsWithinCapacityVolumeAndBodyType() {
        var result = EligibilityPolicy.vehicle(TRUCK, trip("5000", "30", 10, Set.of("BOX")), false);

        assertThat(result).isEqualTo(new Eligibility.Eligible());
    }

    @Test
    void BR07_blocksOverCapacity() {
        assertRejected(EligibilityPolicy.vehicle(TRUCK, trip("5000.01", "1", 1, Set.of()), false), "OVER_CAPACITY");
    }

    @Test
    void BR07_blocksOverVolume() {
        assertRejected(EligibilityPolicy.vehicle(TRUCK, trip("1", "30.001", 1, Set.of()), false), "OVER_VOLUME");
    }

    @Test
    void BR07_blocksUnknownPayloadWhenLoaded() {
        var vehicle = new EligibilityPolicy.VehicleFacts(null, null, null, null, true, true);

        assertRejected(EligibilityPolicy.vehicle(vehicle, trip("1", "500", 0, Set.of()), false), "OVER_CAPACITY");
    }

    @Test
    void BR07_allowsUnknownPayloadAndVolumeWhenNothingToCarry() {
        var vehicle = new EligibilityPolicy.VehicleFacts(null, null, null, null, true, true);

        assertThat(EligibilityPolicy.vehicle(vehicle, trip("0", "500", 0, Set.of()), false))
                .isEqualTo(new Eligibility.Eligible());
    }

    @Test
    void BR07_blocksBodyTypeMismatch() {
        assertRejected(
                EligibilityPolicy.vehicle(TRUCK, trip("1", "1", 0, Set.of("REEFER")), false), "BODY_TYPE_MISMATCH");
        assertRejected(
                EligibilityPolicy.vehicle(TRUCK, trip("1", "1", 0, Set.of("BOX", "REEFER")), false),
                "BODY_TYPE_MISMATCH");
    }

    @Test
    void BR07_blocksExpiredDocument() {
        var vehicle = new EligibilityPolicy.VehicleFacts(new BigDecimal("5000"), null, null, "BOX", true, false);

        assertRejected(EligibilityPolicy.vehicle(vehicle, trip("1", "1", 0, Set.of()), false), "DOCUMENT_EXPIRED");
    }

    @Test
    void BR07_blocksUnavailableVehicle() {
        var vehicle = new EligibilityPolicy.VehicleFacts(new BigDecimal("5000"), null, null, "BOX", false, true);

        assertRejected(EligibilityPolicy.vehicle(vehicle, trip("1", "1", 0, Set.of()), false), "VEHICLE_UNAVAILABLE");
    }

    @Test
    void BR07_reportsEveryReasonTogether() {
        var vehicle =
                new EligibilityPolicy.VehicleFacts(new BigDecimal("10"), new BigDecimal("1"), 1, "BOX", false, false);

        var result = EligibilityPolicy.vehicle(vehicle, trip("11", "2", 2, Set.of("REEFER")), true);

        assertThat(result)
                .isEqualTo(new Eligibility.Rejected(
                        List.of(
                                "OVER_CAPACITY",
                                "OVER_VOLUME",
                                "BODY_TYPE_MISMATCH",
                                "DOCUMENT_EXPIRED",
                                "VEHICLE_UNAVAILABLE"),
                        List.of("SCHEDULE_OVERLAP", "OVER_PALLET_CAPACITY")));
    }

    @Test
    void BR09_warnsOverPalletCapacity() {
        assertWarns(EligibilityPolicy.vehicle(TRUCK, trip("1", "1", 11, Set.of()), false), "OVER_PALLET_CAPACITY");
    }

    @Test
    void BR09_noPalletWarningWhenDataMissing() {
        var vehicle = new EligibilityPolicy.VehicleFacts(new BigDecimal("5000"), null, null, null, true, true);

        assertThat(EligibilityPolicy.vehicle(vehicle, trip("1", "1", 99, Set.of()), false))
                .isEqualTo(new Eligibility.Eligible());
    }

    @Test
    void BR09_warnsNoShareCustomerWhenMixed() {
        var customers = Map.of(UUID.randomUUID(), true, UUID.randomUUID(), false);

        assertWarns(
                EligibilityPolicy.vehicle(TRUCK, trip("1", "1", 0, Set.of(), customers), false), "NO_SHARE_CUSTOMER");
    }

    @Test
    void BR09_noShareCustomerAloneIsNotWarned() {
        var customers = Map.of(UUID.randomUUID(), true);

        assertThat(EligibilityPolicy.vehicle(TRUCK, trip("1", "1", 0, Set.of(), customers), false))
                .isEqualTo(new Eligibility.Eligible());
    }

    @Test
    void BR09_warnsWhenMoreThanMaxCustomers() {
        var customers = Map.of(UUID.randomUUID(), false, UUID.randomUUID(), false, UUID.randomUUID(), false);

        assertWarns(
                EligibilityPolicy.vehicle(TRUCK, trip("1", "1", 0, Set.of(), customers), false),
                "MAX_CUSTOMERS_PER_TRIP");
    }

    @Test
    void BR09_noWarningAtCustomerLimit() {
        var customers = Map.of(UUID.randomUUID(), false, UUID.randomUUID(), false);

        assertThat(EligibilityPolicy.vehicle(TRUCK, trip("1", "1", 0, Set.of(), customers), false))
                .isEqualTo(new Eligibility.Eligible());
    }

    @Test
    void BR09_warnsScheduleOverlap() {
        assertWarns(EligibilityPolicy.vehicle(TRUCK, trip("1", "1", 0, Set.of()), true), "SCHEDULE_OVERLAP");
    }

    @Test
    void BR08_allowsActiveDriverWithMatchingLicense() {
        var result = EligibilityPolicy.driver(new EligibilityPolicy.DriverFacts(false, null, false), false);

        assertThat(result).isEqualTo(new Eligibility.Eligible());
    }

    @Test
    void BR08_blocksExpiredLicense() {
        assertDriverRejected("LICENSE_EXPIRED");
    }

    @Test
    void BR08_blocksLicenseClassMismatch() {
        assertDriverRejected("LICENSE_CLASS_MISMATCH");
    }

    @Test
    void BR08_blocksMissingVehicleWeight() {
        assertDriverRejected("MISSING_VEHICLE_WEIGHT");
    }

    @Test
    void BR08_blocksSuspendedDriverAndReportsLicenseToo() {
        var result = EligibilityPolicy.driver(new EligibilityPolicy.DriverFacts(true, "LICENSE_EXPIRED", false), false);

        assertThat(result)
                .isEqualTo(new Eligibility.Rejected(List.of("LICENSE_EXPIRED", "DRIVER_SUSPENDED"), List.of()));
    }

    @Test
    void BR09_warnsDriverOnLeaveAndOverlap() {
        var result = EligibilityPolicy.driver(new EligibilityPolicy.DriverFacts(false, null, true), true);

        assertThat(result)
                .isEqualTo(new Eligibility.NeedsAcknowledgement(List.of("SCHEDULE_OVERLAP", "DRIVER_ON_LEAVE")));
    }

    @Test
    void BR09_warningsOfResultAreReadable() {
        assertThat(new Eligibility.Eligible().warnings()).isEmpty();
        assertThat(new Eligibility.Eligible().reasons()).isEmpty();
        assertThat(new Eligibility.NeedsAcknowledgement(List.of("SCHEDULE_OVERLAP")).reasons())
                .isEmpty();
    }

    private static void assertDriverRejected(String licenseReason) {
        assertRejected(
                EligibilityPolicy.driver(new EligibilityPolicy.DriverFacts(false, licenseReason, false), false),
                licenseReason);
    }

    private static void assertRejected(Eligibility result, String reason) {
        assertThat(result).isInstanceOf(Eligibility.Rejected.class);
        assertThat(result.reasons()).containsExactly(reason);
    }

    private static void assertWarns(Eligibility result, String warning) {
        assertThat(result).isEqualTo(new Eligibility.NeedsAcknowledgement(List.of(warning)));
    }

    private static EligibilityPolicy.TripFacts trip(String kg, String m3, int pallets, Set<String> bodyTypes) {
        return trip(kg, m3, pallets, bodyTypes, Map.of());
    }

    private static EligibilityPolicy.TripFacts trip(
            String kg, String m3, int pallets, Set<String> bodyTypes, @Nullable Map<UUID, Boolean> noShareByCustomer) {
        return new EligibilityPolicy.TripFacts(
                new TripLoad(new BigDecimal(kg), new BigDecimal(m3), pallets),
                bodyTypes,
                noShareByCustomer == null ? Map.of() : noShareByCustomer,
                2);
    }
}
