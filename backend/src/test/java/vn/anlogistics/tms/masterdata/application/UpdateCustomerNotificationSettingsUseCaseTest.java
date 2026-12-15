package vn.anlogistics.tms.masterdata.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import vn.anlogistics.tms.masterdata.infrastructure.CustomerStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.masterdata.CustomerNotificationSettingsChanged;

/** PLT-07: đổi cấu hình thông báo của khách, ghi nhật ký (BR-30) và phát sự kiện cho notification (Đ-47, Đ-54). */
class UpdateCustomerNotificationSettingsUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-12-15T03:00:00Z");

    private final CompanyContext context = mock(CompanyContext.class);
    private final CustomerStore store = mock(CustomerStore.class);
    private final ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
    private final IdGenerator ids = mock(IdGenerator.class);
    private final UpdateCustomerNotificationSettingsUseCase useCase = new UpdateCustomerNotificationSettingsUseCase(
            context, store, publisher, ids, Clock.fixed(NOW, ZoneOffset.UTC));

    private final UUID company = UUID.randomUUID();
    private final UUID user = UUID.randomUUID();
    private final UUID customer = UUID.randomUUID();
    private final UUID eventId = UUID.randomUUID();

    private void signedIn() {
        when(context.requireCompanyId()).thenReturn(company);
        when(context.currentActor()).thenReturn(Optional.of(new Actor(user, company, Set.of("ADMIN"))));
        when(ids.newId()).thenReturn(eventId);
    }

    private CustomerStore.NotificationSettingsRow row(long version) {
        return new CustomerStore.NotificationSettingsRow(customer, false, List.of(), List.of(), version);
    }

    @Test
    void PLT07_savesAuditsAndPublishesEvent() {
        signedIn();
        when(store.findNotificationSettings(company, customer)).thenReturn(Optional.of(row(2)));
        when(store.updateNotificationSettings(
                        company, customer, true, List.of("a@kho.vn"), List.of("DELIVERED"), 2L, NOW, user))
                .thenReturn(1);

        var view = useCase.handle(new UpdateCustomerNotificationSettingsUseCase.Command(
                customer, true, List.of(" A@kho.vn "), List.of("DELIVERED"), 2));

        assertThat(view.version()).isEqualTo(3);
        assertThat(view.emails()).containsExactly("a@kho.vn");
        var captor = ArgumentCaptor.forClass(Object.class);
        verify(publisher, org.mockito.Mockito.times(2)).publishEvent(captor.capture());
        var audit = captor.getAllValues().stream()
                .filter(AuditRecord.class::isInstance)
                .map(AuditRecord.class::cast)
                .findFirst()
                .orElseThrow();
        assertThat(audit.action()).isEqualTo("CUSTOMER_NOTIFICATION_SETTINGS_UPDATED");
        assertThat(audit.after().toString()).doesNotContain("kho.vn");
        var changed = captor.getAllValues().stream()
                .filter(CustomerNotificationSettingsChanged.class::isInstance)
                .map(CustomerNotificationSettingsChanged.class::cast)
                .findFirst()
                .orElseThrow();
        assertThat(changed.eventId()).isEqualTo(eventId);
        assertThat(changed.emails()).containsExactly("a@kho.vn");
        assertThat(changed.emailEnabled()).isTrue();
    }

    @Test
    void PLT07_staleVersionIsVersionConflict() {
        signedIn();
        when(store.findNotificationSettings(company, customer)).thenReturn(Optional.of(row(5)));

        assertThatThrownBy(() -> useCase.handle(new UpdateCustomerNotificationSettingsUseCase.Command(
                        customer, false, List.of(), List.of(), 2)))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(e -> ((BusinessRuleViolation) e).code())
                .isEqualTo(ErrorCode.VERSION_CONFLICT);
        verify(publisher, never()).publishEvent(any(Object.class));
        verify(store, never())
                .updateNotificationSettings(
                        any(), any(), org.mockito.ArgumentMatchers.anyBoolean(), any(), any(), anyLong(), any(), any());
    }

    @Test
    void PLT07_unknownCustomerIsNotFound() {
        signedIn();
        when(store.findNotificationSettings(company, customer)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.handle(new UpdateCustomerNotificationSettingsUseCase.Command(
                        customer, false, List.of(), List.of(), 0)))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(e -> ((BusinessRuleViolation) e).code())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    void PLT07_invalidEmailIsRejectedBeforeAnyWrite() {
        signedIn();
        when(store.findNotificationSettings(company, customer)).thenReturn(Optional.of(row(0)));

        assertThatThrownBy(() -> useCase.handle(new UpdateCustomerNotificationSettingsUseCase.Command(
                        customer, true, List.of("sai"), List.of(), 0)))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(e -> ((BusinessRuleViolation) e).code())
                .isEqualTo(ErrorCode.VALIDATION_FAILED);
        verify(publisher, never()).publishEvent(any(Object.class));
    }
}
