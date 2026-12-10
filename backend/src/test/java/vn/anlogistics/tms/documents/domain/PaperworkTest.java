package vn.anlogistics.tms.documents.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static vn.anlogistics.tms.documents.domain.PaperworkStatus.COLLECTED_BY_DRIVER;
import static vn.anlogistics.tms.documents.domain.PaperworkStatus.NOT_COLLECTED;
import static vn.anlogistics.tms.documents.domain.PaperworkStatus.NOT_REQUIRED;
import static vn.anlogistics.tms.documents.domain.PaperworkStatus.RECEIVED_BY_OFFICE;
import static vn.anlogistics.tms.documents.domain.PaperworkStatus.RETURNED_TO_CUSTOMER;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import vn.anlogistics.tms.shared.BusinessRuleViolation;

class PaperworkTest {

    @Test
    void BR20_followsTheStepsInOrder() {
        assertThat(Paperwork.initial(true)).isEqualTo(NOT_COLLECTED);
        assertThat(Paperwork.collect(NOT_COLLECTED)).containsExactly(COLLECTED_BY_DRIVER);
        assertThat(Paperwork.receive(COLLECTED_BY_DRIVER)).containsExactly(RECEIVED_BY_OFFICE);
        assertThat(Paperwork.returnToCustomer(RECEIVED_BY_OFFICE, true)).isEqualTo(RETURNED_TO_CUSTOMER);
    }

    @ParameterizedTest
    @EnumSource(
            value = PaperworkStatus.class,
            names = {"NOT_REQUIRED", "NOT_COLLECTED", "COLLECTED_BY_DRIVER", "RETURNED_TO_CUSTOMER"})
    void BR20_cannotSkipStep(PaperworkStatus from) {
        assertThatThrownBy(() -> Paperwork.returnToCustomer(from, true)).isInstanceOf(BusinessRuleViolation.class);
    }

    @Test
    void BR20_returnOnlyWhenCustomerRequires() {
        assertThatThrownBy(() -> Paperwork.returnToCustomer(RECEIVED_BY_OFFICE, false))
                .isInstanceOf(BusinessRuleViolation.class);
    }

    @Test
    void BR20_notRequiredWhenCustomerDoesNotNeedPaperwork() {
        assertThat(Paperwork.initial(false)).isEqualTo(NOT_REQUIRED);
        assertThat(Paperwork.collect(NOT_REQUIRED)).isEmpty();
        assertThatThrownBy(() -> Paperwork.receive(NOT_REQUIRED)).isInstanceOf(BusinessRuleViolation.class);
    }

    @Test
    void BR20_receiveFromNotCollectedRecordsBothSteps() {
        assertThat(Paperwork.receive(NOT_COLLECTED)).containsExactly(COLLECTED_BY_DRIVER, RECEIVED_BY_OFFICE);
    }

    @Test
    void onlyUncollectedPaperworkIsWaived() {
        assertThat(Paperwork.waive(NOT_COLLECTED)).containsExactly(NOT_REQUIRED);
        assertThat(Paperwork.waive(COLLECTED_BY_DRIVER)).isEmpty();
    }
}
