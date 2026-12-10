package vn.anlogistics.tms.documents.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.documents.domain.Paperwork;
import vn.anlogistics.tms.documents.domain.PaperworkStatus;
import vn.anlogistics.tms.documents.infrastructure.PaperworkStore;
import vn.anlogistics.tms.order.OrderApi;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.dispatch.StopTaskCompleted;
import vn.anlogistics.tms.shared.events.order.OrderCancelled;
import vn.anlogistics.tms.shared.events.order.OrderCreated;
import vn.anlogistics.tms.shared.events.order.OrderSplit;
import vn.anlogistics.tms.shared.security.SystemOnly;

/**
 * Giữ chứng từ gốc theo đơn (DOC-01, BR-20): tạo khi có đơn, đánh dấu đã thu khi tài xế báo, bỏ nợ khi đơn huỷ hoặc
 * đã tách (Đ-42). Idempotent theo mã sự kiện (Đ-31).
 */
@Component
class PaperworkListener {

    private static final String CREATED = "documents.order-created";
    private static final String SPLIT = "documents.order-split";
    private static final String CANCELLED = "documents.order-cancelled";
    private static final String COLLECTED = "documents.stop-task-completed";

    private final ProcessedEventRegistry processedEvents;
    private final PaperworkStore store;
    private final PaperworkTransitions transitions;
    private final OrderApi orders;
    private final IdGenerator ids;
    private final Clock clock;

    PaperworkListener(
            ProcessedEventRegistry processedEvents,
            PaperworkStore store,
            PaperworkTransitions transitions,
            OrderApi orders,
            IdGenerator ids,
            Clock clock) {
        this.processedEvents = processedEvents;
        this.store = store;
        this.transitions = transitions;
        this.orders = orders;
        this.ids = ids;
        this.clock = clock;
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(OrderCreated event) {
        if (!processedEvents.firstTime(CREATED, event.eventId())) {
            return;
        }
        insert(
                event.companyId(),
                event.orderId(),
                event.customerId(),
                Paperwork.initial(event.paperworkRequired()),
                event.paperworkReturnRequired());
    }

    /** Đơn con không phát {@code OrderCreated}: chép bản ghi của đơn cha. */
    @SystemOnly
    @ApplicationModuleListener
    void on(OrderSplit event) {
        if (!processedEvents.firstTime(SPLIT, event.eventId())) {
            return;
        }
        var parent = store.findByOrder(event.companyId(), event.parentOrderId()).orElse(null);
        if (parent == null) {
            return;
        }
        var status = Paperwork.initial(parent.status() != PaperworkStatus.NOT_REQUIRED);
        for (UUID child : event.childOrderIds()) {
            insert(event.companyId(), child, parent.customerId(), status, parent.returnRequired());
        }
        waive(event.companyId(), parent, "Đơn đã tách");
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(OrderCancelled event) {
        if (!processedEvents.firstTime(CANCELLED, event.eventId())) {
            return;
        }
        store.findByOrder(event.companyId(), event.orderId())
                .ifPresent(row -> waive(event.companyId(), row, "Đơn đã huỷ"));
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(StopTaskCompleted event) {
        if (!event.paperworkCollected() || !processedEvents.firstTime(COLLECTED, event.eventId())) {
            return;
        }
        UUID companyId = event.companyId();
        if (store.findByOrder(companyId, event.orderId()).isEmpty()) {
            // đơn tạo trước khi có bảng này: tạo lúc tài xế báo đã thu
            orders.dispatchViews(companyId, List.of(event.orderId())).stream()
                    .findFirst()
                    .ifPresent(order ->
                            insert(companyId, order.id(), order.customerId(), PaperworkStatus.NOT_COLLECTED, false));
        }
        var before = store.findByOrder(companyId, event.orderId()).orElse(null);
        if (before == null) {
            return;
        }
        var steps = Paperwork.collect(before.status());
        if (steps.isEmpty()) {
            return;
        }
        var after =
                with(before, steps.getLast(), event.driverId(), event.completedAt(), event.eventId(), before.note());
        transitions.save(companyId, before, after, steps, null);
    }

    private void insert(UUID companyId, UUID orderId, UUID customerId, PaperworkStatus status, boolean returnRequired) {
        store.insert(companyId, ids.newId(), orderId, customerId, status, returnRequired, Instant.now(clock));
    }

    private void waive(UUID companyId, PaperworkStore.Row before, String note) {
        var steps = Paperwork.waive(before.status());
        if (steps.isEmpty()) {
            return;
        }
        var after =
                with(before, steps.getLast(), before.driverId(), before.collectedAt(), before.collectedEventId(), note);
        transitions.save(companyId, before, after, steps, null);
    }

    private static PaperworkStore.Row with(
            PaperworkStore.Row row,
            PaperworkStatus status,
            @Nullable UUID driverId,
            @Nullable Instant collectedAt,
            @Nullable UUID collectedEventId,
            @Nullable String note) {
        return new PaperworkStore.Row(
                row.id(),
                row.orderId(),
                row.customerId(),
                driverId,
                status,
                row.returnRequired(),
                collectedAt,
                collectedEventId,
                row.receivedAt(),
                row.receivedBy(),
                row.returnedAt(),
                row.returnedBy(),
                note,
                row.version());
    }
}
