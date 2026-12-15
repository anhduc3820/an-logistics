package vn.anlogistics.tms.notification.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.notification.domain.TrackedOrder;
import vn.anlogistics.tms.notification.infrastructure.TrackedOrderStore;
import vn.anlogistics.tms.notification.infrastructure.TrackingLinkStore;
import vn.anlogistics.tms.notification.infrastructure.TrackingLinkStore.LinkRow;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;

/** Đường dẫn tạo lười, mỗi đơn một đường dẫn, hạn tính từ lúc đơn kết thúc (TRK-04, Đ-54). */
class TrackingLinksTest {

    private static final Instant NOW = Instant.parse("2026-12-15T03:00:00Z");

    private final TrackedOrderStore orders = mock(TrackedOrderStore.class);
    private final TrackingLinkStore store = mock(TrackingLinkStore.class);
    private final SettingsApi settings = mock(SettingsApi.class);
    private final TrackingLinks links = new TrackingLinks(
            orders, store, settings, UUID::randomUUID, Clock.fixed(NOW, ZoneOffset.UTC), "https://tms.example/");

    private final UUID company = UUID.randomUUID();
    private final UUID orderId = UUID.randomUUID();

    private TrackedOrder order() {
        return TrackedOrder.create(orderId, company, UUID.randomUUID(), "DH-1", "STANDARD", List.of());
    }

    private LinkRow row(Instant expiresAt) {
        return new LinkRow(UUID.randomUUID(), company, orderId, "C".repeat(22), expiresAt, null, 0L);
    }

    @Test
    void TRK04_existingLinkIsReturnedWithoutCreatingAnother() {
        when(store.findActiveByOrder(company, orderId)).thenReturn(Optional.of(row(null)));

        var view = links.getOrCreate(company, orderId, UUID.randomUUID());

        assertThat(view.url()).isEqualTo("https://tms.example/t/" + "C".repeat(22));
        verify(store, never()).insertIfAbsent(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void TRK04_unfinishedOrderGetsLinkWithoutExpiry() {
        when(store.findActiveByOrder(company, orderId)).thenReturn(Optional.empty(), Optional.of(row(null)));
        when(orders.find(company, orderId)).thenReturn(Optional.of(order()));
        when(store.insertIfAbsent(any(), eq(company), eq(orderId), any(), any(), any(), any()))
                .thenReturn(true);

        links.getOrCreate(company, orderId, UUID.randomUUID());

        verify(store).insertIfAbsent(any(), eq(company), eq(orderId), any(), eq(null), any(), eq(NOW));
    }

    @Test
    void TRK04_finishedOrderLinkExpiresExpireDaysAfterFinish() {
        var finishedAt = Instant.parse("2026-12-10T00:00:00Z");
        when(store.findActiveByOrder(company, orderId)).thenReturn(Optional.empty(), Optional.of(row(null)));
        when(orders.find(company, orderId)).thenReturn(Optional.of(order().withStatus("DONE", finishedAt)));
        when(settings.get(company, SettingKey.TRACKING_LINK_EXPIRE_DAYS)).thenReturn(7);
        when(store.insertIfAbsent(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(true);

        links.getOrCreate(company, orderId, null);

        verify(store)
                .insertIfAbsent(any(), any(), any(), any(), eq(Instant.parse("2026-12-17T00:00:00Z")), any(), any());
    }

    @Test
    void TRK04_orderWithoutProjectionIs404() {
        when(store.findActiveByOrder(company, orderId)).thenReturn(Optional.empty());
        when(orders.find(company, orderId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> links.getOrCreate(company, orderId, null))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(e -> ((BusinessRuleViolation) e).code())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    void TRK04_lostRaceReturnsTheLinkThatWon() {
        var winner = row(null);
        when(store.findActiveByOrder(company, orderId)).thenReturn(Optional.empty(), Optional.of(winner));
        when(orders.find(company, orderId)).thenReturn(Optional.of(order()));
        when(store.insertIfAbsent(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(false);

        assertThat(links.getOrCreate(company, orderId, null).code()).isEqualTo(winner.code());
    }

    @Test
    void TRK04_syncExpiryUsesSettingWhenFinishedAndClearsWhenReopened() {
        var finishedAt = Instant.parse("2026-12-15T00:00:00Z");
        when(settings.get(company, SettingKey.TRACKING_LINK_EXPIRE_DAYS)).thenReturn(3);

        links.syncExpiry(company, orderId, finishedAt);
        links.syncExpiry(company, orderId, null);

        verify(store).setExpiry(company, orderId, Instant.parse("2026-12-18T00:00:00Z"), NOW);
        verify(store).setExpiry(company, orderId, null, NOW);
    }
}
