package vn.anlogistics.tms.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import vn.anlogistics.tms.identity.domain.ConsentAction;
import vn.anlogistics.tms.identity.domain.LocationConsentPolicy;
import vn.anlogistics.tms.identity.infrastructure.ConsentStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.events.identity.ConsentGranted;
import vn.anlogistics.tms.shared.events.identity.ConsentWithdrawn;

/** Kiểm thử quy tắc BR-28 phần đồng ý xử lý dữ liệu vị trí (PLT-06, P04-T05). */
class LocationConsentTest {

    private static final Instant NOW = Instant.parse("2026-12-03T10:00:00Z");
    private static final UUID COMPANY_ID = UUID.fromString("00000000-0000-7000-8000-000000000001");
    private static final UUID DRIVER_ID = UUID.fromString("00000000-0000-7000-8000-000000000050");
    private static final UUID DEVICE_ID = UUID.fromString("00000000-0000-7000-8000-000000000099");

    private CompanyContext context;
    private ConsentStore store;
    private ApplicationEventPublisher events;
    private RecordDriverConsentUseCase useCase;

    @BeforeEach
    void setUp() {
        context = mock(CompanyContext.class);
        store = mock(ConsentStore.class);
        events = mock(ApplicationEventPublisher.class);
        when(context.requireCompanyId()).thenReturn(COMPANY_ID);
        when(context.currentActor()).thenReturn(Optional.of(new Actor(DRIVER_ID, COMPANY_ID, Set.of("DRIVER"))));
        useCase = new RecordDriverConsentUseCase(
                context, store, UUID::randomUUID, events, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void BR28_grantStoresConsentAndPublishesEvent() {
        when(store.findActive(COMPANY_ID, DRIVER_ID)).thenReturn(Optional.empty());

        var status = useCase.handle(new RecordDriverConsentUseCase.Command(
                ConsentAction.GRANT, LocationConsentPolicy.CURRENT_VERSION, DEVICE_ID));

        assertThat(status.consented()).isTrue();
        assertThat(status.grantedPolicyVersion()).isEqualTo(LocationConsentPolicy.CURRENT_VERSION);
        verify(store).insertGrant(any(), any(), any(), any(), any(), any(), any());

        var captor = ArgumentCaptor.forClass(Object.class);
        verify(events, org.mockito.Mockito.atLeastOnce()).publishEvent(captor.capture());
        assertThat(captor.getAllValues()).anySatisfy(ev -> {
            assertThat(ev).isInstanceOf(ConsentGranted.class);
            var granted = (ConsentGranted) ev;
            assertThat(granted.userId()).isEqualTo(DRIVER_ID);
            assertThat(granted.policyVersion()).isEqualTo(LocationConsentPolicy.CURRENT_VERSION);
            assertThat(granted.schemaVersion()).isEqualTo(1);
        });
    }

    @Test
    void BR28_withdrawPublishesEvent() {
        var existingId = UUID.randomUUID();
        when(store.findActive(COMPANY_ID, DRIVER_ID))
                .thenReturn(Optional.of(new ConsentStore.ConsentRow(
                        existingId,
                        COMPANY_ID,
                        DRIVER_ID,
                        LocationConsentPolicy.CURRENT_VERSION,
                        NOW.minusSeconds(3600),
                        null,
                        DEVICE_ID,
                        "127.0.0.1")));

        var status = useCase.handle(new RecordDriverConsentUseCase.Command(ConsentAction.WITHDRAW, null, DEVICE_ID));

        assertThat(status.consented()).isFalse();
        verify(store).withdrawActive(COMPANY_ID, DRIVER_ID, NOW);
        var captor = ArgumentCaptor.forClass(Object.class);
        verify(events, org.mockito.Mockito.atLeastOnce()).publishEvent(captor.capture());
        assertThat(captor.getAllValues()).anySatisfy(ev -> {
            assertThat(ev).isInstanceOf(ConsentWithdrawn.class);
            var withdrawn = (ConsentWithdrawn) ev;
            assertThat(withdrawn.userId()).isEqualTo(DRIVER_ID);
            assertThat(withdrawn.withdrawnAt()).isEqualTo(NOW);
            assertThat(withdrawn.schemaVersion()).isEqualTo(1);
        });
    }

    @Test
    void BR28_newPolicyVersionRequiresConsentAgain() {
        assertThat(LocationConsentPolicy.isEffectiveFor("1.0", null, "2.0")).isFalse();
        assertThat(LocationConsentPolicy.isEffectiveFor("2.0", null, "2.0")).isTrue();
        assertThat(LocationConsentPolicy.isEffectiveFor("2.0", NOW, "2.0")).isFalse();
        assertThat(LocationConsentPolicy.isEffectiveFor(null, null, "2.0")).isFalse();

        assertThatThrownBy(() ->
                        useCase.handle(new RecordDriverConsentUseCase.Command(ConsentAction.GRANT, "0.9", DEVICE_ID)))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(ex -> ((BusinessRuleViolation) ex).code())
                .isEqualTo(ErrorCode.VALIDATION_FAILED);
    }
}
