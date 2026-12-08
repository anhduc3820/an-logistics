package vn.anlogistics.tms.notification.application;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.identity.IdentityApi;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.fleet.DocumentExpired;
import vn.anlogistics.tms.shared.security.Permission;

class DocumentNotificationListenerTest {

    private final ProcessedEventRegistry processed = mock(ProcessedEventRegistry.class);
    private final Notifier notifier = mock(Notifier.class);
    private final IdentityApi identity = mock(IdentityApi.class);
    private final DocumentNotificationListener listener =
            new DocumentNotificationListener(processed, notifier, identity);

    private final UUID company = UUID.randomUUID();
    private final UUID vehicle = UUID.randomUUID();
    private final UUID dispatcher = UUID.randomUUID();

    @Test
    void replayedEventNotifiesNobody() {
        when(processed.firstTime(any(), any())).thenReturn(false);

        listener.on(expired());

        verifyNoInteractions(notifier);
    }

    @Test
    void BR21_expiredVehicleDocumentTellsDispatchers() {
        when(processed.firstTime(any(), any())).thenReturn(true);
        when(identity.userIdsWithPermission(company, Permission.TRIP_DISPATCH)).thenReturn(List.of(dispatcher));

        listener.on(expired());

        verify(notifier)
                .notify(new Notifier.Message(
                        company,
                        dispatcher,
                        "DOCUMENT_EXPIRED",
                        Notifier.Priority.NORMAL,
                        "Đăng kiểm của xe 51C-900.05 đã hết hạn từ ngày 06/12/2026",
                        "Vehicle",
                        vehicle));
    }

    private DocumentExpired expired() {
        return new DocumentExpired(
                UUID.randomUUID(),
                Instant.EPOCH,
                company,
                UUID.randomUUID(),
                "VEHICLE",
                vehicle,
                "51C-900.05",
                "Đăng kiểm",
                LocalDate.of(2026, 12, 6),
                -3,
                null);
    }
}
