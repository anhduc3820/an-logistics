package vn.anlogistics.tms.fleet.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import vn.anlogistics.tms.fleet.domain.DriverStatus;
import vn.anlogistics.tms.fleet.infrastructure.DriverStore;
import vn.anlogistics.tms.identity.IdentityApi;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.events.fleet.DriverAvailabilityChanged;

/** TC-304-U1: chỉ báo điều phối khi tài xế thật sự đổi từ làm được sang không, hoặc ngược lại (BR-08, Đ-74). */
class UpdateDriverUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-12-26T02:00:00Z");

    private final UUID company = UUID.randomUUID();
    private final UUID id = UUID.randomUUID();
    private final UUID user = UUID.randomUUID();

    @Test
    void BR08_suspendingPublishesOnce() {
        assertThat(change("ACTIVE", null, "SUSPENDED", null))
                .extracting(DriverAvailabilityChanged::available)
                .containsExactly(false);
    }

    @Test
    void BR08_archivingCountsAsUnavailable() {
        assertThat(change("ACTIVE", null, "ACTIVE", NOW))
                .extracting(DriverAvailabilityChanged::available)
                .containsExactly(false);
    }

    @Test
    void BR08_reactivatingSaysAvailable() {
        assertThat(change("SUSPENDED", null, "ACTIVE", null))
                .extracting(DriverAvailabilityChanged::available)
                .containsExactly(true);
    }

    @Test
    void BR08_savingWithoutAChangePublishesNothing() {
        assertThat(change("ACTIVE", null, "ACTIVE", null)).isEmpty();
        assertThat(change("SUSPENDED", null, "SUSPENDED", NOW)).isEmpty();
    }

    private List<DriverAvailabilityChanged> change(
            String from, @Nullable Instant archivedBefore, String to, @Nullable Instant archivedAfter) {
        var context = mock(CompanyContext.class);
        var actor = mock(Actor.class);
        when(actor.userId()).thenReturn(UUID.randomUUID());
        when(context.requireCompanyId()).thenReturn(company);
        when(context.currentActor()).thenReturn(Optional.of(actor));
        var store = mock(DriverStore.class);
        when(store.findById(company, id)).thenReturn(Optional.of(row(from, archivedBefore)));
        when(store.update(eq(company), eq(id), any(), any())).thenReturn(row(to, archivedAfter));
        var events = mock(ApplicationEventPublisher.class);
        new UpdateDriverUseCase(
                        context,
                        mock(IdentityApi.class),
                        store,
                        events,
                        UUID::randomUUID,
                        Clock.fixed(NOW, ZoneOffset.UTC))
                .handle(
                        id,
                        new UpdateDriverUseCase.Command(
                                null, null, DriverStatus.valueOf(to), null, null, archivedAfter != null, 0));
        var published = ArgumentCaptor.forClass(Object.class);
        verify(events, atLeastOnce()).publishEvent(published.capture());
        return published.getAllValues().stream()
                .filter(DriverAvailabilityChanged.class::isInstance)
                .map(DriverAvailabilityChanged.class::cast)
                .toList();
    }

    private DriverStore.Row row(String status, @Nullable Instant archivedAt) {
        return new DriverStore.Row(id, company, null, user, null, status, null, null, archivedAt, NOW, NOW, 0);
    }
}
