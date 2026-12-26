package vn.anlogistics.tms.masterdata.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;

class VehicleTypePolicyTest {

    @Test
    void parsesValidKindAndBodyTypeAndRejectsInvalid() {
        assertThat(VehicleKind.parse("TRUCK")).isEqualTo(VehicleKind.TRUCK);
        assertThat(BodyType.parseOptional("CLOSED")).isEqualTo(BodyType.CLOSED);
        assertThat(BodyType.parseOptional(null)).isNull();
        assertThat(BodyType.parseOptional("  ")).isNull();

        assertThatThrownBy(() -> VehicleKind.parse("BOAT"))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(ex -> ((BusinessRuleViolation) ex).code())
                .isEqualTo(ErrorCode.VALIDATION_FAILED);
        assertThatThrownBy(() -> BodyType.parseOptional("UNKNOWN"))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(ex -> ((BusinessRuleViolation) ex).code())
                .isEqualTo(ErrorCode.VALIDATION_FAILED);
    }

    @Test
    void rejectsNegativeMetricsAndAcceptsValidMetrics() {
        assertThatCode(() -> VehicleTypePolicy.validateMetrics(
                        new BigDecimal("5000.00"),
                        new BigDecimal("8500.00"),
                        new BigDecimal("25.500"),
                        (short) 10,
                        new BigDecimal("6.20"),
                        new BigDecimal("2.10"),
                        new BigDecimal("2.00")))
                .doesNotThrowAnyException();

        assertThatThrownBy(() -> VehicleTypePolicy.validateMetrics(
                        new BigDecimal("-1"), null, null, (short) -2, null, null, null))
                .isInstanceOf(BusinessRuleViolation.class)
                .satisfies(ex -> {
                    var v = (BusinessRuleViolation) ex;
                    assertThat(v.code()).isEqualTo(ErrorCode.VALIDATION_FAILED);
                    assertThat(v.details()).hasSize(2);
                });
    }

    /** Đ-77: số không vừa cột {@code numeric} phải là lỗi của ô nhập, không phải lỗi 500. */
    @Test
    void rejectsMetricsThatDoNotFitTheColumns() {
        assertThatCode(() -> VehicleTypePolicy.validateMetrics(
                        new BigDecimal("9999999999.99"), null, null, null, new BigDecimal("999.99"), null, null))
                .doesNotThrowAnyException();

        assertThatThrownBy(() -> VehicleTypePolicy.validateMetrics(
                        new BigDecimal("1E15"),
                        new BigDecimal("9999999999.995"),
                        new BigDecimal("1000000000"),
                        null,
                        new BigDecimal("1000"),
                        null,
                        null))
                .isInstanceOfSatisfying(
                        BusinessRuleViolation.class,
                        ex -> assertThat(ex.details())
                                .extracting(v -> v.field() + ":" + v.code())
                                .containsExactly(
                                        "payloadKg:TOO_LARGE",
                                        "grossWeightKg:TOO_LARGE",
                                        "volumeM3:TOO_LARGE",
                                        "innerLengthM:TOO_LARGE"));
    }
}
