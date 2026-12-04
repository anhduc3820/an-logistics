package vn.anlogistics.tms.fleet.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;

class PlateNormalizerTest {

    @Test
    void normalizesSpacingDotsDashesAndCase() {
        assertThat(PlateNormalizer.normalize("51C-123.45")).isEqualTo("51C12345");
        assertThat(PlateNormalizer.normalize(" 51c 12345 ")).isEqualTo("51C12345");
        assertThat(PlateNormalizer.normalize("50R-012.34")).isEqualTo("50R01234");
    }

    @Test
    void rejectsBlankOrPunctuationOnly() {
        assertThatThrownBy(() -> PlateNormalizer.normalize("   "))
                .isInstanceOf(BusinessRuleViolation.class)
                .satisfies(
                        ex -> assertThat(((BusinessRuleViolation) ex).code()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        assertThatThrownBy(() -> PlateNormalizer.normalize("---..."))
                .isInstanceOf(BusinessRuleViolation.class)
                .satisfies(
                        ex -> assertThat(((BusinessRuleViolation) ex).code()).isEqualTo(ErrorCode.VALIDATION_FAILED));
    }

    @Test
    void enumsContainExpectedValues() {
        assertThat(VehicleAvailability.values())
                .containsExactly(
                        VehicleAvailability.AVAILABLE, VehicleAvailability.MAINTENANCE, VehicleAvailability.SUSPENDED);
        assertThat(VehicleOwnership.values()).containsExactly(VehicleOwnership.OWNED, VehicleOwnership.LEASED);
        assertThat(DocumentOwnerType.values()).containsExactly(DocumentOwnerType.VEHICLE, DocumentOwnerType.DRIVER);
        assertThat(LicenseScheme.values()).containsExactly(LicenseScheme.LEGACY_2017, LicenseScheme.LAW_2024);
    }
}
