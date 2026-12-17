package vn.anlogistics.tms.dispatch.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;
import vn.anlogistics.tms.dispatch.infrastructure.WorkItemStore;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.execution.StopIssueReported;
import vn.anlogistics.tms.shared.security.SystemOnly;

/**
 * BR-13, BR-06: mỗi ngoại lệ hoặc giao thất bại của tài xế tạo một việc cần xử lý {@code STOP_ISSUE}, chưa gán người
 * phụ trách (Đ-41). Idempotent theo mã sự kiện (Đ-31).
 */
@Component
class StopIssueListener {

    static final String LISTENER_NAME = "dispatch.stop-issue";

    /** Tên ngoại lệ theo BR-13 (Đ-12), để người điều phối không phải đọc mã kỹ thuật. */
    private static final Map<String, String> ISSUE_NAMES = Map.of(
            "NOT_READY", "Hàng chưa sẵn sàng",
            "SHORT", "Thiếu hàng",
            "OVER", "Thừa hàng",
            "WRONG_GOODS", "Sai hàng",
            "DAMAGED", "Hàng hư hỏng",
            "PARTIAL_REJECT", "Từ chối một phần");

    private final ProcessedEventRegistry processedEvents;
    private final WorkItemStore store;
    private final ReturnCargo cargo;
    private final SettingsApi settings;
    private final ObjectMapper json;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    StopIssueListener(
            ProcessedEventRegistry processedEvents,
            WorkItemStore store,
            ReturnCargo cargo,
            SettingsApi settings,
            ObjectMapper json,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events) {
        this.processedEvents = processedEvents;
        this.store = store;
        this.cargo = cargo;
        this.settings = settings;
        this.json = json;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(StopIssueReported event) {
        if (!processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            return;
        }
        Instant now = Instant.now(clock);
        UUID itemId = ids.newId();
        String title = event.issueType() == null
                ? "Việc tại điểm thất bại, cần xử lý"
                : "Ngoại lệ tại điểm: " + ISSUE_NAMES.getOrDefault(event.issueType(), event.issueType());
        store.openStopIssue(itemId, event, json.writeValueAsString(event.items()), title, now);
        events.publishEvent(
                new AuditRecord(event.companyId(), "WORK_ITEM_OPENED", "WorkItem", itemId, null, title, null, null));
        autoAttach(event.companyId(), itemId, now);
    }

    /** Đ-17: tham số bật thì gắn đơn trả ngay; việc cần xử lý vẫn mở để điều phối xem lại. */
    private void autoAttach(UUID companyId, UUID itemId, Instant now) {
        if (!settings.get(companyId, SettingKey.DISPATCH_RETURN_AUTO_ATTACH)) {
            return;
        }
        var item = store.findReturnContext(companyId, itemId).orElse(null);
        if (item == null || item.tripId() == null || !cargo.canAttach(companyId, item.tripId())) {
            return;
        }
        cargo.cargoOf(companyId, item)
                .filter(ReturnCargo.Cargo::hasQuantities)
                .ifPresent(onBoard -> store.setReturnOrder(
                        companyId, itemId, cargo.attach(companyId, item, onBoard, null, null), now));
    }
}
