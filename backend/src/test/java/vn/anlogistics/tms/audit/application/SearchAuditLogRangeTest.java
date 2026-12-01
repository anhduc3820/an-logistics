package vn.anlogistics.tms.audit.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;

/** Khoảng thời gian tra cứu nhật ký: đầu vào sai là 422, không để cơ sở dữ liệu ném 500 (tab 4 § Mã lỗi). */
class SearchAuditLogRangeTest {

    static final Instant NOV = Instant.parse("2026-11-01T00:00:00Z");
    static final Instant DEC = Instant.parse("2026-12-01T00:00:00Z");

    private static void assertRejected(Instant from, Instant to, String field, String code) {
        assertThatThrownBy(() -> SearchAuditLogUseCase.requireValidRange(from, to))
                .isInstanceOfSatisfying(BusinessRuleViolation.class, violation -> {
                    assertThat(violation.code()).isEqualTo(ErrorCode.VALIDATION_FAILED);
                    assertThat(violation.details()).singleElement().satisfies(detail -> {
                        assertThat(detail.field()).isEqualTo(field);
                        assertThat(detail.code()).isEqualTo(code);
                    });
                });
    }

    @Test
    void acceptsOpenAndOrderedRanges() {
        assertThatCode(() -> {
                    SearchAuditLogUseCase.requireValidRange(null, null);
                    SearchAuditLogUseCase.requireValidRange(NOV, null);
                    SearchAuditLogUseCase.requireValidRange(null, DEC);
                    SearchAuditLogUseCase.requireValidRange(NOV, DEC);
                    SearchAuditLogUseCase.requireValidRange(
                            Instant.parse("0001-01-01T00:00:00Z"), Instant.parse("9999-12-31T23:59:59Z"));
                })
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsEmptyOrReversedRange() {
        assertRejected(NOV, NOV, "to", "INVALID_RANGE");
        assertRejected(DEC, NOV, "to", "INVALID_RANGE");
    }

    @Test
    void rejectsTimesOutsideTheSupportedYears() {
        assertRejected(Instant.parse("+300000-01-01T00:00:00Z"), null, "from", "OUT_OF_RANGE");
        assertRejected(null, Instant.parse("+1000000000-01-01T00:00:00Z"), "to", "OUT_OF_RANGE");
        assertRejected(Instant.parse("-0001-01-01T00:00:00Z"), null, "from", "OUT_OF_RANGE");
    }
}
