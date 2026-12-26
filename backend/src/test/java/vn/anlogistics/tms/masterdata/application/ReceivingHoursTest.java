package vn.anlogistics.tms.masterdata.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.ApplicationEventPublisher;
import vn.anlogistics.tms.masterdata.infrastructure.LocationStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;

/** Giờ nhận hàng phải là JSON trước khi xuống cột {@code jsonb} (Đ-77). */
class ReceivingHoursTest {

    private static final String VALID = "[{\"dow\":[1,2],\"from\":\"07:00\",\"to\":\"17:00\"}]";

    @ParameterizedTest
    @ValueSource(strings = {"07:00-17:00", "{\"a\":", "", "[1] x"})
    void createRejectsText(String hours) {
        assertThatThrownBy(() -> create(hours))
                .isInstanceOfSatisfying(
                        BusinessRuleViolation.class,
                        ex -> assertThat(ex.details())
                                .extracting(v -> v.field() + ":" + v.code())
                                .containsExactly("receivingHoursJson:INVALID_JSON"));
    }

    @Test
    void createAcceptsJsonAndNothing() {
        assertThat(create(VALID).receivingHoursJson()).isEqualTo(VALID);
        assertThat(create(null).receivingHoursJson()).isNull();
    }

    private static ListLocationsUseCase.LocationView create(@org.jspecify.annotations.Nullable String hours) {
        var context = mock(CompanyContext.class);
        var company = UUID.randomUUID();
        when(context.requireCompanyId()).thenReturn(company);
        when(context.currentActor())
                .thenReturn(Optional.of(new Actor(UUID.randomUUID(), company, Set.of("DISPATCHER"))));
        return new CreateLocationUseCase(
                        context,
                        mock(LocationStore.class),
                        UUID::randomUUID,
                        mock(ApplicationEventPublisher.class),
                        Clock.systemUTC())
                .handle(new CreateLocationUseCase.Command(
                        null, "Kho", "12 Lê Lợi", 10.7, 106.7, null, hours, null, null, null, null));
    }
}
