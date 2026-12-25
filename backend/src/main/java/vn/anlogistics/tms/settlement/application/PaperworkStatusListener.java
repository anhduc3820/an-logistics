package vn.anlogistics.tms.settlement.application;

import java.time.Clock;
import java.time.Instant;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.settlement.infrastructure.StatementStore;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.documents.PaperworkStatusChanged;
import vn.anlogistics.tms.shared.security.SystemOnly;

/** Nghe {@code PaperworkStatusChanged} để cập nhật cột chứng từ và xếp kỳ đơn chờ chứng từ (BR-20, BR-23, Đ-43). */
@Component
class PaperworkStatusListener {

    static final String PAPERWORK_STATUS = "settlement.paperwork-status-changed";

    private final ProcessedEventRegistry processedEvents;
    private final StatementStore store;
    private final SettlementLineMaterializer materializer;
    private final Clock clock;

    PaperworkStatusListener(
            ProcessedEventRegistry processedEvents,
            StatementStore store,
            SettlementLineMaterializer materializer,
            Clock clock) {
        this.processedEvents = processedEvents;
        this.store = store;
        this.materializer = materializer;
        this.clock = clock;
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(PaperworkStatusChanged event) {
        if (!processedEvents.firstTime(PAPERWORK_STATUS, event.eventId())) {
            return;
        }
        store.lockCompany(event.companyId());
        store.savePaperworkStatus(
                event.companyId(), event.orderId(), event.status(), event.occurredAt(), Instant.now(clock));
        materializer.materializeOrder(event.companyId(), event.orderId(), event);
    }
}
