package vn.anlogistics.tms.notification.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.identity.IdentityApi;
import vn.anlogistics.tms.notification.application.PushSender.Delivery;
import vn.anlogistics.tms.notification.application.PushSender.PushMessage;
import vn.anlogistics.tms.notification.application.PushSender.PushResult;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;

class PushDeliveryListenerTest {

    private final IdentityApi identity = mock(IdentityApi.class);
    private final ProcessedEventRegistry processed = mock(ProcessedEventRegistry.class);
    private final List<PushMessage> sent = new ArrayList<>();
    private final List<Delivery> deliveries = new ArrayList<>();

    private final UUID company = UUID.randomUUID();
    private final UUID user = UUID.randomUUID();
    private final UUID trip = UUID.randomUUID();
    private final IdentityApi.PushSubscription alive = subscription("https://push.example.com/alive");
    private final IdentityApi.PushSubscription gone = subscription("https://push.example.com/gone");
    private final IdentityApi.PushSubscription broken = subscription("https://push.example.com/broken");

    private final PushDeliveryListener listener =
            new PushDeliveryListener(processed, identity, (to, message, delivery) -> {
                if (to.equals(broken)) {
                    throw new IllegalStateException("mạng lỗi");
                }
                sent.add(message);
                deliveries.add(delivery);
                return to.equals(gone) ? PushResult.GONE : PushResult.SENT;
            });

    @Test
    void removesSubscriptionTheProviderNoLongerKnows() {
        when(processed.firstTime(any(), any())).thenReturn(true);
        when(identity.pushSubscriptionsOf(company, user)).thenReturn(List.of(broken, gone, alive));

        listener.on(requested("TRIP_DISPATCHED", false));

        assertThat(sent).hasSize(2);
        verify(identity).removePushSubscription(company, gone.id());
        verify(identity, never()).removePushSubscription(company, alive.id());
        verify(identity, never()).removePushSubscription(company, broken.id());
    }

    @Test
    void replayedRequestSendsNothing() {
        when(processed.firstTime(any(), any())).thenReturn(false);

        listener.on(requested("TRIP_DISPATCHED", false));

        assertThat(sent).isEmpty();
        verifyNoInteractions(identity);
    }

    @Test
    void contentIsOnlyTypeTripAndTitle() {
        assertThat(Arrays.stream(PushMessage.class.getRecordComponents()).map(c -> c.getName()))
                .containsExactly("type", "tripId", "title");
    }

    @Test
    void cancelledTripIsSentWithHighUrgency() {
        when(processed.firstTime(any(), any())).thenReturn(true);
        when(identity.pushSubscriptionsOf(company, user)).thenReturn(List.of(alive));

        listener.on(requested("TRIP_CANCELLED", true));

        assertThat(deliveries)
                .singleElement()
                .satisfies(d -> assertThat(d.urgent()).isTrue());
    }

    private PushRequested requested(String type, boolean urgent) {
        return new PushRequested(UUID.randomUUID(), company, user, type, trip, "Chuyến CX-2612-00001", urgent);
    }

    private static IdentityApi.PushSubscription subscription(String endpoint) {
        return new IdentityApi.PushSubscription(UUID.randomUUID(), endpoint, "key", "secret");
    }
}
