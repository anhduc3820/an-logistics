package vn.anlogistics.tms.execution.application;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.execution.infrastructure.ConsentLookupStore;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.identity.ConsentGranted;
import vn.anlogistics.tms.shared.events.identity.ConsentWithdrawn;
import vn.anlogistics.tms.shared.security.SystemOnly;

/** Lắng nghe sự kiện đồng ý vị trí từ {@code identity} một cách idempotent (Đ-24, Đ-31). */
@Component
class ConsentLookupListener {

    private static final String LISTENER_NAME = "execution.consent-lookup";

    private final ProcessedEventRegistry processedEvents;
    private final ConsentLookupStore store;

    ConsentLookupListener(ProcessedEventRegistry processedEvents, ConsentLookupStore store) {
        this.processedEvents = processedEvents;
        this.store = store;
    }

    @SystemOnly
    @ApplicationModuleListener
    void onConsentGranted(ConsentGranted event) {
        if (!processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            return;
        }
        store.recordGranted(event.companyId(), event.userId(), event.policyVersion(), event.grantedAt());
    }

    @SystemOnly
    @ApplicationModuleListener
    void onConsentWithdrawn(ConsentWithdrawn event) {
        if (!processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            return;
        }
        store.recordWithdrawn(event.companyId(), event.userId(), event.policyVersion(), event.withdrawnAt());
    }
}
