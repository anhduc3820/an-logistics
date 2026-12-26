package vn.anlogistics.tms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.masterdata.domain.StatementTemplateCode;
import vn.anlogistics.tms.settlement.domain.StatementTemplate;
import vn.anlogistics.tms.shared.BusinessRuleViolation;

/** Danh sách mã ở {@code masterdata} khớp các mẫu mà {@code settlement} dựng được; hai module không gọi nhau. */
class StatementTemplateCodeTest {

    @Test
    void BUG011_everyCodeHasATemplateAndEveryTemplateHasACode() {
        assertThat(StatementTemplateCode.values())
                .allSatisfy(code ->
                        assertThat(StatementTemplate.isKnown(code.name())).isTrue());
        assertThat(StatementTemplate.class.getPermittedSubclasses()).hasSameSizeAs(StatementTemplateCode.values());
        assertThat(Arrays.stream(StatementTemplateCode.values())
                        .map(c -> StatementTemplate.of(c.name()).code()))
                .containsExactly("STANDARD", "BY_STOP");
    }

    @Test
    void BUG011_blankMeansStandardAndUnknownIsRejected() {
        assertThat(StatementTemplateCode.parse(null)).isEqualTo(StatementTemplateCode.STANDARD);
        assertThat(StatementTemplateCode.parse(" ")).isEqualTo(StatementTemplateCode.STANDARD);
        assertThat(StatementTemplateCode.parse(" BY_STOP ")).isEqualTo(StatementTemplateCode.BY_STOP);
        assertThatThrownBy(() -> StatementTemplateCode.parse("KHONG_CO"))
                .isInstanceOfSatisfying(
                        BusinessRuleViolation.class,
                        ex -> assertThat(ex.details())
                                .singleElement()
                                .satisfies(v -> assertThat(v.code()).isEqualTo("INVALID_STATEMENT_TEMPLATE")));
    }
}
