package vn.anlogistics.tms.notification.application;

import java.time.Duration;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.identity.IdentityApi;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.security.SystemOnly;

/**
 * Đẩy tới mọi thiết bị của người nhận. Đẩy không đảm bảo tới nơi (BR-29 lo phần chưa mở xem), nên lỗi một thiết bị
 * chỉ ghi log, không làm sự kiện bị phát lại.
 */
@Component
class PushDeliveryListener {

    private static final Logger log = LoggerFactory.getLogger(PushDeliveryListener.class);

    /** Tab 6 § Web Push: 1 giờ cho thông báo về chuyến. */
    private static final Duration TRIP_TTL = Duration.ofHours(1);
    /** Đ-19: tin SOS quá cũ thì bỏ, đã có leo thang. */
    private static final Duration SOS_TTL = Duration.ofMinutes(5);

    static final String LISTENER_NAME = "notification.push-delivery";

    private final ProcessedEventRegistry processedEvents;
    private final IdentityApi identity;
    private final List<PushSender> senders;

    PushDeliveryListener(ProcessedEventRegistry processedEvents, IdentityApi identity, List<PushSender> senders) {
        this.processedEvents = processedEvents;
        this.identity = identity;
        this.senders = List.copyOf(senders);
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(PushRequested event) {
        if (!processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            return;
        }
        var message = new PushSender.PushMessage(event.type(), event.tripId(), event.title());
        var delivery = new PushSender.Delivery(event.urgent(), event.type().startsWith("SOS") ? SOS_TTL : TRIP_TTL);
        for (var subscription : identity.pushSubscriptionsOf(event.companyId(), event.userId())) {
            try {
                var sender = senders.stream()
                        .filter(s -> s.supports(subscription.channel()))
                        .findFirst();
                if (sender.isEmpty()) {
                    log.warn("push_no_sender subscriptionId={} channel={}", subscription.id(), subscription.channel());
                    continue;
                }
                switch (sender.get().send(subscription, message, delivery)) {
                    case GONE -> identity.removePushSubscription(event.companyId(), subscription.id());
                    case FAILED -> log.warn("push_failed subscriptionId={} type={}", subscription.id(), event.type());
                    case SENT -> {}
                }
            } catch (RuntimeException e) {
                // không ghi endpoint hay khoá vào log
                log.warn(
                        "push_failed subscriptionId={} type={} error={}",
                        subscription.id(),
                        event.type(),
                        e.getClass().getSimpleName());
            }
        }
    }
}
