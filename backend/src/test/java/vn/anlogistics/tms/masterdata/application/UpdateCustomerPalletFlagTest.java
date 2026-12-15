package vn.anlogistics.tms.masterdata.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import vn.anlogistics.tms.masterdata.infrastructure.CustomerStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.CompanyContext;

/** BR-33: cờ thu hồi vỏ pallet trên khách; PUT không gửi trường thì giữ giá trị cũ (tương thích ngược). */
class UpdateCustomerPalletFlagTest {

    private static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");

    private final UUID company = UUID.randomUUID();
    private final UUID customerId = UUID.randomUUID();
    private final CustomerStore store = mock(CustomerStore.class);
    private final CompanyContext context = mock(CompanyContext.class);
    private final UpdateCustomerUseCase useCase = new UpdateCustomerUseCase(
            context, store, mock(ApplicationEventPublisher.class), Clock.fixed(NOW, ZoneOffset.UTC));

    private void givenExisting(boolean palletRequired) {
        when(context.requireCompanyId()).thenReturn(company);
        when(context.currentActor()).thenReturn(Optional.of(new Actor(UUID.randomUUID(), company, Set.of("ADMIN"))));
        when(store.findCustomer(company, customerId))
                .thenReturn(Optional.of(new CustomerStore.CustomerRow(
                        customerId,
                        company,
                        "GAOQI",
                        "Gaoqi",
                        null,
                        null,
                        null,
                        null,
                        null,
                        (short) 0,
                        (short) 1,
                        false,
                        false,
                        true,
                        false,
                        false,
                        palletRequired,
                        false,
                        null,
                        null,
                        3)));
        when(store.updateCustomer(any(), anyLong(), any(), any())).thenReturn(1);
    }

    private CustomerStore.CustomerRow update(Boolean palletReturnRequired) {
        useCase.handle(new UpdateCustomerUseCase.Command(
                customerId,
                "GAOQI",
                "Gaoqi",
                null,
                null,
                null,
                null,
                null,
                (short) 0,
                (short) 1,
                false,
                false,
                true,
                false,
                false,
                palletReturnRequired,
                false,
                null,
                false,
                3));
        var captor = ArgumentCaptor.forClass(CustomerStore.CustomerRow.class);
        verify(store).updateCustomer(captor.capture(), anyLong(), any(), any());
        return captor.getValue();
    }

    @Test
    void BR33_updateWithoutFieldKeepsExistingFlag() {
        givenExisting(true);
        assertThat(update(null).palletReturnRequired()).isTrue();
    }

    @Test
    void BR33_updateCanTurnFlagOffAndOn() {
        givenExisting(true);
        assertThat(update(false).palletReturnRequired()).isFalse();
    }

    @Test
    void BR33_updateCanTurnFlagOn() {
        givenExisting(false);
        assertThat(update(true).palletReturnRequired()).isTrue();
    }
}
