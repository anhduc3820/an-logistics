package vn.anlogistics.tms.execution.application;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.dispatch.CorrectionApplied;
import vn.anlogistics.tms.shared.security.SystemOnly;

/**
 * BR-22, Đ-08: nhận {@code CorrectionApplied}, tính lại dữ kiện phát sinh của chuyến với {@code revision + 1} và phát
 * {@code BillableFactsRecorded}. Idempotent theo {@code eventId} (Đ-31).
 */
@Component
class CorrectionAppliedListener {

    static final String LISTENER_NAME = "execution.correction-applied";

    private final ProcessedEventRegistry processedEvents;
    private final BillableFactsRecorder recorder;

    CorrectionAppliedListener(ProcessedEventRegistry processedEvents, BillableFactsRecorder recorder) {
        this.processedEvents = processedEvents;
        this.recorder = recorder;
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(CorrectionApplied event) {
        if (!processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            return;
        }
        recorder.record(event.companyId(), event.tripId(), event.eventId(), null, true);
    }
}
