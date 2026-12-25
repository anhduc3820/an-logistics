package vn.anlogistics.tms.settlement.application;

import java.time.Clock;
import java.time.Instant;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.settlement.infrastructure.StatementStore;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.execution.BillableFactsRecorded;
import vn.anlogistics.tms.shared.security.SystemOnly;

/** Nghe {@code BillableFactsRecorded}, bỏ qua bản có {@code revision} cũ hơn hoặc bằng bản đã có (Đ-08). */
@Component
class FactsListener {

    static final String BILLABLE_FACTS = "settlement.billable-facts-recorded";

    private final ProcessedEventRegistry processedEvents;
    private final StatementStore store;
    private final SettlementLineMaterializer materializer;
    private final Clock clock;

    FactsListener(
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
    void on(BillableFactsRecorded event) {
        if (!processedEvents.firstTime(BILLABLE_FACTS, event.eventId())) {
            return;
        }
        store.lockCompany(event.companyId());
        Instant now = Instant.now(clock);
        if (!store.saveBillableFactsIfNewer(event, now)) {
            return;
        }
        event.facts().stream()
                .map(BillableFactsRecorded.Fact::orderId)
                .filter(id -> id != null)
                .distinct()
                .forEach(orderId -> store.linkOrderToTrip(event.companyId(), orderId, event.tripId(), now));
        materializer.materializeOrdersOfTrip(event.companyId(), event.tripId(), event);
    }
}
