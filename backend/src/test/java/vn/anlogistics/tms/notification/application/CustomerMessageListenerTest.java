package vn.anlogistics.tms.notification.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import vn.anlogistics.tms.notification.domain.CustomerNotificationSettings;
import vn.anlogistics.tms.notification.domain.MessageKind;
import vn.anlogistics.tms.notification.domain.TrackedOrder;
import vn.anlogistics.tms.notification.domain.TrackedOrder.Point;
import vn.anlogistics.tms.notification.infrastructure.CustomerNotificationSettingsStore;
import vn.anlogistics.tms.notification.infrastructure.OutboundMessageStore;
import vn.anlogistics.tms.notification.infrastructure.TrackedOrderStore;
import vn.anlogistics.tms.shared.events.dispatch.StopTaskCompleted;
import vn.anlogistics.tms.shared.events.masterdata.CustomerNotificationSettingsChanged;
import vn.anlogistics.tms.shared.events.order.OrderStatusChanged;
import vn.anlogistics.tms.shared.events.settlement.PeriodClosed;

/** Gửi email cho khách: đúng sự việc, đúng người, một lần (PLT-07, Đ-47). */
class CustomerMessageListenerTest {

    private static final Instant NOW = Instant.parse("2026-12-15T03:00:00Z");

    private final TrackedOrderStore orders = mock(TrackedOrderStore.class);
    private final CustomerNotificationSettingsStore settings = mock(CustomerNotificationSettingsStore.class);
    private final OutboundMessageStore messages = mock(OutboundMessageStore.class);
    private final OutboundMessageSender sender = mock(OutboundMessageSender.class);
    private final TrackingLinks links = mock(TrackingLinks.class);
    private final CustomerMessageListener listener = new CustomerMessageListener(
            orders,
            settings,
            messages,
            sender,
            new MailComposer(),
            links,
            UUID::randomUUID,
            Clock.fixed(NOW, ZoneOffset.UTC));

    private final UUID company = UUID.randomUUID();
    private final UUID customer = UUID.randomUUID();
    private final UUID orderId = UUID.randomUUID();
    private final UUID pickup = UUID.randomUUID();
    private final UUID delivery = UUID.randomUUID();

    @BeforeEach
    void defaults() {
        when(sender.channel()).thenReturn("EMAIL");
        when(sender.send(any())).thenReturn(new OutboundMessageSender.Result.Sent());
        when(messages.insertPending(any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(true);
        when(links.getOrCreate(company, orderId, null))
                .thenReturn(new TrackingLinkView(
                        UUID.randomUUID(),
                        orderId,
                        "C".repeat(22),
                        "https://tms.example/t/" + "C".repeat(22),
                        null,
                        0L));
    }

    private TrackedOrder order(String type) {
        return TrackedOrder.create(
                orderId,
                company,
                customer,
                "DH-9",
                type,
                List.of(
                        Point.planned(pickup, "PICKUP", 1, null, null, null),
                        Point.planned(delivery, "DELIVERY", 2, null, null, null)));
    }

    private void configured(MessageKind... kinds) {
        when(settings.find(company, customer))
                .thenReturn(Optional.of(new CustomerNotificationSettings(
                        customer, company, true, List.of("a@kh.vn", "b@kh.vn"), Set.of(kinds))));
    }

    private StopTaskCompleted pickupDone(UUID eventId) {
        return new StopTaskCompleted(
                eventId,
                NOW,
                company,
                1,
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                orderId,
                pickup,
                null,
                "DONE",
                NOW,
                null,
                NOW,
                null,
                null,
                List.of(),
                false,
                false,
                null,
                null);
    }

    @Test
    void PLT07_deliveredMailCarriesTrackingLinkForEveryRecipient() {
        configured(MessageKind.DELIVERED);
        when(orders.find(company, orderId)).thenReturn(Optional.of(order("STANDARD")));

        listener.on(new OrderStatusChanged(UUID.randomUUID(), NOW, company, orderId, "IN_TRANSIT", "DONE"));

        var captor = ArgumentCaptor.forClass(OutboundMessageSender.Message.class);
        verify(sender, org.mockito.Mockito.times(2)).send(captor.capture());
        assertThat(captor.getAllValues())
                .extracting(OutboundMessageSender.Message::recipient)
                .containsExactly("a@kh.vn", "b@kh.vn");
        assertThat(captor.getValue().textBody()).contains("https://tms.example/t/" + "C".repeat(22));
        assertThat(captor.getValue().htmlBody()).contains("DH-9");
        verify(messages, org.mockito.Mockito.times(2)).markSent(any(), eq(NOW));
    }

    @Test
    void PLT07_sendsOncePerEventRecipientChannel() {
        configured(MessageKind.DELIVERED);
        when(orders.find(company, orderId)).thenReturn(Optional.of(order("STANDARD")));
        when(messages.insertPending(any(), any(), any(), any(), any(), any(), eq("a@kh.vn"), any()))
                .thenReturn(false);
        when(messages.insertPending(any(), any(), any(), any(), any(), any(), eq("b@kh.vn"), any()))
                .thenReturn(true);

        listener.on(new OrderStatusChanged(UUID.randomUUID(), NOW, company, orderId, null, "DONE"));

        var captor = ArgumentCaptor.forClass(OutboundMessageSender.Message.class);
        verify(sender).send(captor.capture());
        assertThat(captor.getValue().recipient()).isEqualTo("b@kh.vn");
    }

    @Test
    void PLT07_disabledCustomerGetsNothing() {
        when(orders.find(company, orderId)).thenReturn(Optional.of(order("STANDARD")));
        when(settings.find(company, customer)).thenReturn(Optional.empty());

        listener.on(new OrderStatusChanged(UUID.randomUUID(), NOW, company, orderId, null, "DONE"));

        verifyNoInteractions(sender);
        verify(links, never()).getOrCreate(any(), any(), any());
    }

    @Test
    void PLT07_eventNotSelectedGetsNothing() {
        configured(MessageKind.PICKED_UP);
        when(orders.find(company, orderId)).thenReturn(Optional.of(order("STANDARD")));

        listener.on(new OrderStatusChanged(UUID.randomUUID(), NOW, company, orderId, null, "DONE"));

        verifyNoInteractions(sender);
    }

    @Test
    void PLT07_cancelledOrderSendsNothing() {
        listener.on(new OrderStatusChanged(UUID.randomUUID(), NOW, company, orderId, null, "CANCELLED"));

        verifyNoInteractions(orders, sender);
    }

    @Test
    void PLT07_returnOrderPickupNotSent() {
        configured(MessageKind.PICKED_UP);
        when(orders.find(company, orderId)).thenReturn(Optional.of(order("RETURN")));

        listener.on(pickupDone(UUID.randomUUID()));

        verifyNoInteractions(sender);
    }

    @Test
    void PLT07_pickupIsAnnouncedOnceForFirstPickup() {
        configured(MessageKind.PICKED_UP);
        when(orders.find(company, orderId)).thenReturn(Optional.of(order("STANDARD")));

        listener.on(pickupDone(UUID.randomUUID()));

        verify(sender, org.mockito.Mockito.times(2)).send(any());
    }

    @Test
    void PLT07_failedPickupTaskSendsNothing() {
        var failed = new StopTaskCompleted(
                UUID.randomUUID(),
                NOW,
                company,
                1,
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                orderId,
                pickup,
                null,
                "FAILED",
                NOW,
                null,
                NOW,
                null,
                null,
                List.of(),
                false,
                false,
                null,
                null);

        listener.on(failed);

        verifyNoInteractions(orders, sender);
    }

    @Test
    void PLT07_failureRecordedFailedWithoutFullEmail() {
        configured(MessageKind.DELIVERY_FAILED);
        when(orders.find(company, orderId)).thenReturn(Optional.of(order("STANDARD")));
        when(sender.send(any())).thenReturn(new OutboundMessageSender.Result.Failed("MessageRejected"));

        listener.on(new OrderStatusChanged(UUID.randomUUID(), NOW, company, orderId, null, "FAILED"));

        verify(messages, org.mockito.Mockito.times(2)).markFailed(any(), eq("MessageRejected"), eq(NOW));
        verify(messages, never()).markSent(any(), any());
    }

    @Test
    void PLT07_statementReadyGoesToCustomerOfThePeriod() {
        configured(MessageKind.STATEMENT_READY);
        var period = UUID.randomUUID();

        listener.on(new PeriodClosed(UUID.randomUUID(), NOW, company, period, customer, 1, List.of(), List.of()));

        var captor = ArgumentCaptor.forClass(OutboundMessageSender.Message.class);
        verify(sender, org.mockito.Mockito.times(2)).send(captor.capture());
        assertThat(captor.getValue().subject()).contains("bảng kê");
        verify(messages, org.mockito.Mockito.times(2))
                .insertPending(any(), eq(company), any(), eq(null), eq(period), eq("EMAIL"), any(), any());
    }

    @Test
    void PLT07_settingsChangeUpdatesTheCopy() {
        listener.on(new CustomerNotificationSettingsChanged(
                UUID.randomUUID(), NOW, company, customer, true, List.of("a@kh.vn"), List.of("DELIVERED")));

        verify(settings).upsert(company, customer, true, List.of("a@kh.vn"), List.of("DELIVERED"), NOW);
    }
}
