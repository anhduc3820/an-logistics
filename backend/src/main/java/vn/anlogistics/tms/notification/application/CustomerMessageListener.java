package vn.anlogistics.tms.notification.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.notification.domain.EmailMask;
import vn.anlogistics.tms.notification.domain.MessageKind;
import vn.anlogistics.tms.notification.domain.MessagePolicy;
import vn.anlogistics.tms.notification.infrastructure.CustomerNotificationSettingsStore;
import vn.anlogistics.tms.notification.infrastructure.OutboundMessageStore;
import vn.anlogistics.tms.notification.infrastructure.TrackedOrderStore;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.dispatch.StopTaskCompleted;
import vn.anlogistics.tms.shared.events.masterdata.CustomerNotificationSettingsChanged;
import vn.anlogistics.tms.shared.events.order.OrderStatusChanged;
import vn.anlogistics.tms.shared.events.settlement.PeriodClosed;
import vn.anlogistics.tms.shared.security.SystemOnly;

/**
 * Gửi email cho khách hàng hợp đồng khi đã lấy hàng, đã giao, giao không được, bảng kê sẵn sàng (PLT-07, Đ-47, Đ-54).
 * Duy nhất theo {@code (event_id, recipient, channel)}: nhận lại cùng sự kiện không gửi lại. Mặc định tắt theo khách.
 */
@Component
class CustomerMessageListener {

    private static final Logger LOG = LoggerFactory.getLogger(CustomerMessageListener.class);

    private final TrackedOrderStore orders;
    private final CustomerNotificationSettingsStore settings;
    private final OutboundMessageStore messages;
    private final OutboundMessageSender sender;
    private final MailComposer composer;
    private final TrackingLinks links;
    private final IdGenerator ids;
    private final Clock clock;

    CustomerMessageListener(
            TrackedOrderStore orders,
            CustomerNotificationSettingsStore settings,
            OutboundMessageStore messages,
            OutboundMessageSender sender,
            MailComposer composer,
            TrackingLinks links,
            IdGenerator ids,
            Clock clock) {
        this.orders = orders;
        this.settings = settings;
        this.messages = messages;
        this.sender = sender;
        this.composer = composer;
        this.links = links;
        this.ids = ids;
        this.clock = clock;
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(CustomerNotificationSettingsChanged event) {
        settings.upsert(
                event.companyId(),
                event.customerId(),
                event.emailEnabled(),
                event.emails(),
                event.events(),
                Instant.now(clock));
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(StopTaskCompleted event) {
        if (!"DONE".equals(event.status()) && !"DONE_WITH_ISSUES".equals(event.status())) {
            return;
        }
        orders.find(event.companyId(), event.orderId()).ifPresent(order -> {
            if (MessagePolicy.announcesPickup(order, event.orderPointId())) {
                sendForOrder(
                        MessageKind.PICKED_UP,
                        event.eventId(),
                        event.companyId(),
                        order.customerId(),
                        order.orderId(),
                        order.orderCode());
            }
        });
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(OrderStatusChanged event) {
        var kind = MessageKind.forOrderStatus(event.toStatus());
        if (kind.isEmpty()) {
            return;
        }
        orders.find(event.companyId(), event.orderId())
                .ifPresent(order -> sendForOrder(
                        kind.get(),
                        event.eventId(),
                        event.companyId(),
                        order.customerId(),
                        order.orderId(),
                        order.orderCode()));
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(PeriodClosed event) {
        var config = settings.find(event.companyId(), event.customerId());
        if (config.isEmpty()) {
            return;
        }
        for (String recipient : config.get().emailRecipients(MessageKind.STATEMENT_READY)) {
            deliver(
                    MessageKind.STATEMENT_READY,
                    event.eventId(),
                    event.companyId(),
                    null,
                    event.periodId(),
                    recipient,
                    null,
                    null);
        }
    }

    private void sendForOrder(
            MessageKind kind, UUID eventId, UUID companyId, UUID customerId, UUID orderId, String orderCode) {
        var config = settings.find(companyId, customerId);
        if (config.isEmpty()) {
            return;
        }
        List<String> recipients = config.get().emailRecipients(kind);
        if (recipients.isEmpty()) {
            return;
        }
        String link = links.getOrCreate(companyId, orderId, null).url();
        for (String recipient : recipients) {
            deliver(kind, eventId, companyId, orderId, null, recipient, orderCode, link);
        }
    }

    private void deliver(
            MessageKind kind,
            UUID eventId,
            UUID companyId,
            @Nullable UUID orderId,
            @Nullable UUID periodId,
            String recipient,
            @Nullable String orderCode,
            @Nullable String link) {
        UUID id = ids.newId();
        Instant now = Instant.now(clock);
        if (!messages.insertPending(id, companyId, eventId, orderId, periodId, sender.channel(), recipient, now)) {
            return;
        }
        var result = sender.send(composer.compose(kind, recipient, orderCode, link));
        switch (result) {
            case OutboundMessageSender.Result.Sent sent -> messages.markSent(id, Instant.now(clock));
            case OutboundMessageSender.Result.Failed failed -> {
                LOG.warn("Không gửi được tin {} tới {}: {}", kind, EmailMask.mask(recipient), failed.errorCode());
                messages.markFailed(id, failed.errorCode(), Instant.now(clock));
            }
        }
    }
}
