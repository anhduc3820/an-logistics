package vn.anlogistics.tms.tracking.application;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.identity.ConsentGranted;
import vn.anlogistics.tms.shared.events.identity.ConsentWithdrawn;
import vn.anlogistics.tms.shared.security.SystemOnly;
import vn.anlogistics.tms.tracking.infrastructure.TrackingConsentStore;

/** Giữ bảng tra cứu đồng ý vị trí của {@code tracking} từ sự kiện {@code identity}, idempotent (Đ-24, BR-28). */
@Component
class TrackingConsentListener {

    private static final String LISTENER_NAME = "tracking.consent-lookup";

    private final ProcessedEventRegistry processedEvents;
    private final TrackingConsentStore store;

    TrackingConsentListener(ProcessedEventRegistry processedEvents, TrackingConsentStore store) {
        this.processedEvents = processedEvents;
        this.store = store;
    }

    @SystemOnly
    @ApplicationModuleListener
    void onConsentGranted(ConsentGranted event) {
        if (processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            store.recordGranted(event.companyId(), event.userId(), event.policyVersion(), event.grantedAt());
        }
    }

    @SystemOnly
    @ApplicationModuleListener
    void onConsentWithdrawn(ConsentWithdrawn event) {
        if (processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            store.recordWithdrawn(event.companyId(), event.userId(), event.policyVersion(), event.withdrawnAt());
        }
    }
}
