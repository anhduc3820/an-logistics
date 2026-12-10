package vn.anlogistics.tms.notification.application;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.identity.IdentityApi;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.dispatch.TripCancelled;
import vn.anlogistics.tms.shared.events.dispatch.TripDispatched;
import vn.anlogistics.tms.shared.events.dispatch.TripRejected;
import vn.anlogistics.tms.shared.security.Permission;

class TripNotificationListenerTest {

    private final ProcessedEventRegistry processed = mock(ProcessedEventRegistry.class);
    private final Notifier notifier = mock(Notifier.class);
    private final IdentityApi identity = mock(IdentityApi.class);
    private final TripNotificationListener listener = new TripNotificationListener(processed, notifier, identity);

    private final UUID company = UUID.randomUUID();
    private final UUID trip = UUID.randomUUID();
    private final UUID driver = UUID.randomUUID();

    @Test
    void replayedEventNotifiesNobody() {
        when(processed.firstTime(any(), any())).thenReturn(false);

        listener.on(new TripDispatched(UUID.randomUUID(), Instant.EPOCH, company, trip, "CX-2612-00001", driver));

        verifyNoInteractions(notifier);
    }

    @Test
    void dispatchedTripTellsTheDriverWithTripCodeOnly() {
        when(processed.firstTime(any(), any())).thenReturn(true);

        listener.on(new TripDispatched(UUID.randomUUID(), Instant.EPOCH, company, trip, "CX-2612-00001", driver));

        verify(notifier)
                .notify(Notifier.Message.aboutTrip(
                        company,
                        driver,
                        "TRIP_DISPATCHED",
                        Notifier.Priority.NORMAL,
                        "Bạn có chuyến mới CX-2612-00001",
                        trip));
    }

    @Test
    void cancelledTripIsHighPriority() {
        when(processed.firstTime(any(), any())).thenReturn(true);

        listener.on(new TripCancelled(UUID.randomUUID(), Instant.EPOCH, company, trip, "CX-2612-00001", driver));

        verify(notifier)
                .notify(Notifier.Message.aboutTrip(
                        company,
                        driver,
                        "TRIP_CANCELLED",
                        Notifier.Priority.HIGH,
                        "Chuyến CX-2612-00001 đã bị huỷ",
                        trip));
    }

    @Test
    void cancelledTripWithoutDriverNotifiesNobody() {
        when(processed.firstTime(any(), any())).thenReturn(true);

        listener.on(new TripCancelled(UUID.randomUUID(), Instant.EPOCH, company, trip, "CX-2612-00001", null));

        verifyNoInteractions(notifier);
    }

    @Test
    void BR29_rejectionTellsEveryoneWhoCanDispatch() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        when(processed.firstTime(any(), any())).thenReturn(true);
        when(identity.userIdsWithPermission(company, Permission.TRIP_DISPATCH)).thenReturn(List.of(first, second));

        listener.on(
                new TripRejected(UUID.randomUUID(), Instant.EPOCH, company, trip, "CX-2612-00001", driver, "HEALTH"));

        for (UUID user : List.of(first, second)) {
            verify(notifier)
                    .notify(Notifier.Message.aboutTrip(
                            company,
                            user,
                            "TRIP_REJECTED",
                            Notifier.Priority.NORMAL,
                            "Tài xế từ chối chuyến CX-2612-00001",
                            trip));
        }
    }

    @Test
    void BR13_issueTellsEveryoneWhoHandlesWorkItemsAndOnlyOnce() {
        UUID handler = UUID.randomUUID();
        when(processed.firstTime(any(), any())).thenReturn(true, false);
        when(identity.userIdsWithPermission(company, Permission.WORKITEM_HANDLE))
                .thenReturn(List.of(handler));
        var event = new vn.anlogistics.tms.shared.events.execution.StopIssueReported(
                UUID.randomUUID(),
                Instant.EPOCH,
                company,
                driver,
                trip,
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                "SHORT",
                "OTHER",
                List.of());

        listener.on(event);
        listener.on(event);

        verify(notifier)
                .notify(Notifier.Message.aboutTrip(
                        company,
                        handler,
                        "STOP_ISSUE",
                        Notifier.Priority.NORMAL,
                        "Tài xế báo ngoại lệ tại điểm",
                        trip));
    }
}
