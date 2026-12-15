package vn.anlogistics.tms.notification.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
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
import vn.anlogistics.tms.notification.infrastructure.TrackingLinkStore;
import vn.anlogistics.tms.notification.infrastructure.TrackingLinkStore.LinkRow;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;

/** Thu hồi đường dẫn theo dõi: ghi nhật ký (BR-30), đúng phiên bản, đúng công ty (TRK-04, Đ-47). */
class RevokeTrackingLinkUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-12-15T03:00:00Z");

    private final CompanyContext context = mock(CompanyContext.class);
    private final TrackingLinkStore store = mock(TrackingLinkStore.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final RevokeTrackingLinkUseCase useCase =
            new RevokeTrackingLinkUseCase(context, store, events, Clock.fixed(NOW, ZoneOffset.UTC));

    private final UUID company = UUID.randomUUID();
    private final UUID user = UUID.randomUUID();
    private final UUID linkId = UUID.randomUUID();
    private final UUID orderId = UUID.randomUUID();

    private void signedIn() {
        when(context.requireCompanyId()).thenReturn(company);
        when(context.currentActor()).thenReturn(Optional.of(new Actor(user, company, Set.of("DISPATCHER"))));
    }

    private LinkRow row() {
        return new LinkRow(linkId, company, orderId, "C".repeat(22), null, null, 3L);
    }

    private static ErrorCode code(Throwable t) {
        return ((BusinessRuleViolation) t).code();
    }

    @Test
    void TRK04_revokeWritesAuditRecord() {
        signedIn();
        when(store.findById(company, linkId)).thenReturn(Optional.of(row()));
        when(store.revoke(company, linkId, 3L, user, NOW)).thenReturn(1);

        useCase.handle(linkId, 3L);

        var captor = ArgumentCaptor.forClass(AuditRecord.class);
        verify(events).publishEvent(captor.capture());
        assertThat(captor.getValue().action()).isEqualTo("TRACKING_LINK_REVOKED");
        assertThat(captor.getValue().entityId()).isEqualTo(linkId);
        assertThat(captor.getValue().companyId()).isEqualTo(company);
    }

    @Test
    void TRK04_wrongVersionIsVersionConflictAndWritesNoAudit() {
        signedIn();
        when(store.findById(company, linkId)).thenReturn(Optional.of(row()));
        when(store.revoke(company, linkId, 1L, user, NOW)).thenReturn(0);

        assertThatThrownBy(() -> useCase.handle(linkId, 1L))
                .isInstanceOf(BusinessRuleViolation.class)
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.VERSION_CONFLICT));
        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void TRK04_linkOfAnotherCompanyIs404() {
        signedIn();
        when(store.findById(company, linkId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.handle(linkId, 3L))
                .isInstanceOf(BusinessRuleViolation.class)
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.NOT_FOUND));
        verify(store, never()).revoke(any(), any(), org.mockito.ArgumentMatchers.anyLong(), any(), any());
    }
}
