package vn.anlogistics.tms.dispatch.application;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.dispatch.infrastructure.WorkItemStore;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.execution.UndeliveredEventReceived;
import vn.anlogistics.tms.shared.events.execution.UndeliveredEventResolved;
import vn.anlogistics.tms.shared.security.SystemOnly;

/**
 * Sự kiện điện thoại không gửi được tạo việc cần xử lý; việc đóng khi sự kiện đã được xử lý (Đ-62). Hai tin có thể tới
 * sai thứ tự, nên dấu "đã xử lý" ghi theo mã sự kiện của điện thoại, chung cho cả hai.
 */
@Component
class UndeliveredEventListener {

    private static final String LISTENER_NAME = "dispatch.undelivered-events";
    private static final DateTimeFormatter LOCAL_TIME =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

    private final ProcessedEventRegistry processedEvents;
    private final WorkItemStore store;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    UndeliveredEventListener(
            ProcessedEventRegistry processedEvents,
            WorkItemStore store,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events) {
        this.processedEvents = processedEvents;
        this.store = store;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(UndeliveredEventReceived event) {
        if (!processedEvents.firstTime(LISTENER_NAME, event.undeliveredEventId())) {
            return;
        }
        boolean sos = "SOS_RAISED".equals(event.type());
        String title = sos ? sosTitle(event.deviceTime()) : "Thao tác của tài xế chưa vào được hệ thống";
        UUID itemId = ids.newId();
        store.openUndeliveredEvent(
                itemId,
                event.companyId(),
                sos ? "SOS" : "DATA_ANOMALY",
                sos ? "CRITICAL" : "NORMAL",
                title,
                event.tripId(),
                event.undeliveredEventId(),
                event.driverUserId(),
                Instant.now(clock));
        events.publishEvent(
                new AuditRecord(event.companyId(), "WORK_ITEM_OPENED", "WorkItem", itemId, null, title, null, null));
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(UndeliveredEventResolved event) {
        // chỉ để tin "đã nhận" tới sau không mở việc nữa; dấu bị dọn sau 30 ngày nên luôn đóng, dù có phải lần đầu
        processedEvents.firstTime(LISTENER_NAME, event.undeliveredEventId());
        store.closeBySourceRef(
                event.companyId(),
                WorkItemStore.UNDELIVERED_EVENT,
                event.undeliveredEventId(),
                noteOf(event),
                Instant.now(clock),
                event.officeUserId());
    }

    /** SOS có thể tới sau nhiều giờ mất sóng: tiêu đề phải nói lúc bấm, không phải lúc nhận. */
    static String sosTitle(@Nullable Instant pressedAt) {
        return pressedAt == null
                ? "Tài xế bấm SOS, không rõ giờ bấm"
                : "Tài xế bấm SOS lúc " + LOCAL_TIME.format(pressedAt);
    }

    private static String noteOf(UndeliveredEventResolved event) {
        if (event.note() != null) {
            return event.note();
        }
        return event.officeUserId() == null ? "Ứng dụng tài xế đã gửi lại được thao tác này" : "Đã nhập bù";
    }
}
