package vn.anlogistics.tms.dispatch.application;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.dispatch.domain.CargoOnBoard;
import vn.anlogistics.tms.dispatch.domain.StopTaskStatus;
import vn.anlogistics.tms.dispatch.domain.TripStatus;
import vn.anlogistics.tms.dispatch.infrastructure.TripStopStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.dispatch.infrastructure.WorkItemStore;
import vn.anlogistics.tms.order.OrderApi;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.IdGenerator;

/**
 * Đơn dở dang khi chuyến dừng lại (Đ-60, DEC-02, DEC-07): xác định đơn nào còn hàng trên xe và mở việc cần xử lý
 * {@code STOP_ISSUE}, mỗi đơn một việc. Chạy trong giao dịch của người gọi.
 */
@Component
class StrandedOrders {

    private static final String SKIP_GROUP = "SKIP";

    private final TripStopStore stopStore;
    private final WorkItemStore workItems;
    private final OrderApi orders;
    private final SettingsApi settings;
    private final IdGenerator ids;
    private final ApplicationEventPublisher events;

    StrandedOrders(
            TripStopStore stopStore,
            WorkItemStore workItems,
            OrderApi orders,
            SettingsApi settings,
            IdGenerator ids,
            ApplicationEventPublisher events) {
        this.stopStore = stopStore;
        this.workItems = workItems;
        this.orders = orders;
        this.settings = settings;
        this.ids = ids;
        this.events = events;
    }

    /** Các đơn đã lấy hàng (ở chuyến này hoặc chuyến trước) mà chưa giao hết phần của chuyến này. */
    Set<UUID> onBoard(UUID companyId, UUID tripId) {
        return undelivered(companyId, tripId).keySet();
    }

    /** Như {@link #onBoard}, kèm các điểm giao của chuyến này chưa giao được. */
    private Map<UUID, Set<UUID>> undelivered(UUID companyId, UUID tripId) {
        var tasks = stopStore.findTasks(companyId, tripId).stream()
                .filter(t -> t.status() != StopTaskStatus.CANCELLED && t.status() != StopTaskStatus.TRANSFERRED)
                .toList();
        Map<UUID, Boolean> pickup = new HashMap<>();
        orders.dispatchViews(
                        companyId,
                        tasks.stream()
                                .map(TripStore.TaskRow::orderId)
                                .distinct()
                                .toList())
                .forEach(order -> Stream.concat(order.points().stream(), order.earlierPoints().stream())
                        .forEach(p -> pickup.put(p.id(), "PICKUP".equals(p.type()))));
        Map<UUID, CargoOnBoard.Cargo> cargo = tasks.stream()
                .filter(t -> !pickup.getOrDefault(t.orderPointId(), false))
                .collect(Collectors.groupingBy(
                        TripStore.TaskRow::orderId,
                        Collectors.collectingAndThen(
                                Collectors.mapping(TripStore.TaskRow::orderPointId, Collectors.toSet()),
                                points -> new CargoOnBoard.Cargo(points, null))));
        var done = tasks.stream()
                .filter(t -> t.status() == StopTaskStatus.DONE || t.status() == StopTaskStatus.DONE_WITH_ISSUES)
                .map(t -> new CargoOnBoard.Done(
                        t.orderId(), t.orderPointId(), pickup.getOrDefault(t.orderPointId(), false)))
                .toList();
        var preloaded = new HashSet<>(TripCompletion.preloaded(tasks, pickup).keySet());
        // chuyến còn điểm lấy của đơn thì hàng lấy ở chuyến khác vẫn có thể đang trên xe
        cargo.keySet().stream()
                .filter(orderId -> !preloaded.contains(orderId) && loadedElsewhere(companyId, tripId, orderId, pickup))
                .forEach(preloaded::add);
        return CargoOnBoard.remaining(done, cargo, preloaded);
    }

    /**
     * Đã lấy được hàng của đơn ở chuyến khác không còn chạy; chuyến đó còn chạy thì hàng nằm trên xe của nó. Không so thứ
     * tự tạo chuyến, vì đơn thêm được vào chuyến có từ trước.
     */
    private boolean loadedElsewhere(UUID companyId, UUID tripId, UUID orderId, Map<UUID, Boolean> pickup) {
        return stopStore.findOrderTasks(companyId, orderId).stream()
                .filter(t -> !t.tripId().equals(tripId) && t.tripStatus() != TripStatus.IN_PROGRESS)
                .map(TripStopStore.OrderTask::task)
                .anyMatch(t -> pickup.getOrDefault(t.orderPointId(), false)
                        && (t.status() == StopTaskStatus.DONE || t.status() == StopTaskStatus.DONE_WITH_ISSUES));
    }

    /**
     * Việc cần xử lý cho đơn có điểm bị bỏ qua. Đơn đã huỷ hoặc đã kết thúc thì không cần xếp lại nên không mở.
     *
     * @param skipReasons mã lý do bỏ qua, nhóm {@code SKIP}
     */
    void openForSkipped(
            UUID companyId, UUID tripId, UUID orderId, List<String> skipReasons, boolean onBoard, Instant now) {
        if (!orders.isOrderAssignable(companyId, orderId)) {
            return;
        }
        var labels = settings.listActiveReasonCodes(companyId).stream()
                .filter(r -> SKIP_GROUP.equals(r.groupCode()))
                .collect(Collectors.toMap(
                        SettingsApi.ReasonCodeSummary::code, SettingsApi.ReasonCodeSummary::label, (a, b) -> a));
        var parts = new ArrayList<String>();
        skipReasons.forEach(code -> parts.add(labels.getOrDefault(code, code)));
        String reason = parts.isEmpty() ? "" : " (" + String.join(", ", parts) + ")";
        open(
                companyId,
                tripId,
                orderId,
                "Điểm bị bỏ qua khi kết thúc chuyến" + reason
                        + (onBoard
                                ? ": hàng còn trên xe, xếp đơn vào chuyến mới hoặc huỷ đơn để trả hàng"
                                : ": xếp đơn vào chuyến mới"),
                now);
    }

    /** Đơn còn hàng trên xe mà đơn trả chưa bao hết, sắp theo mã đơn (Đ-60, DEC-07; Đ-63). */
    List<LoadedOrder> loadedOrders(UUID companyId, UUID tripId) {
        var onBoard = undelivered(companyId, tripId).entrySet().stream()
                .filter(e -> !allReturned(companyId, e.getKey(), e.getValue()))
                .map(Map.Entry::getKey)
                .toList();
        return orders.dispatchViews(companyId, onBoard).stream()
                .map(o -> new LoadedOrder(o.id(), o.code()))
                .sorted(Comparator.comparing(LoadedOrder::code))
                .toList();
    }

    private boolean allReturned(UUID companyId, UUID orderId, Set<UUID> undelivered) {
        var returned = workItems.returnCoverage(companyId, orderId, null);
        return returned.wholeOrder()
                || (!undelivered.isEmpty() && undelivered.stream().allMatch(returned::covers));
    }

    record LoadedOrder(UUID id, String code) {}

    /** Việc cần xử lý khi huỷ chuyến còn hàng. Đơn đã kết thúc hoặc đã huỷ có việc riêng từ trước nên không mở thêm. */
    void openForCancelledTrip(UUID companyId, UUID tripId, UUID orderId, Instant now) {
        if (orders.isOrderAssignable(companyId, orderId)) {
            open(
                    companyId,
                    tripId,
                    orderId,
                    "Chuyến bị huỷ khi hàng còn trên xe: xếp đơn vào chuyến mới hoặc huỷ đơn để trả hàng",
                    now);
        }
    }

    void open(UUID companyId, UUID tripId, UUID orderId, String title, Instant now) {
        UUID itemId = ids.newId();
        workItems.openForOrder(itemId, companyId, tripId, orderId, title, now);
        audit(companyId, itemId, title);
    }

    /** Mỗi điểm lấy hẹn lại một việc, kể cả khi đơn được giao lại rồi kết thúc lần nữa (Đ-63). */
    void openForPickup(UUID companyId, UUID tripId, UUID orderId, UUID orderPointId, String title, Instant now) {
        if (workItems.existsForPoint(companyId, orderId, orderPointId)) {
            return;
        }
        UUID itemId = ids.newId();
        workItems.openForPoint(itemId, companyId, tripId, orderId, orderPointId, title, now);
        audit(companyId, itemId, title);
    }

    private void audit(UUID companyId, UUID itemId, String title) {
        events.publishEvent(
                new AuditRecord(companyId, "WORK_ITEM_OPENED", "WorkItem", itemId, null, title, null, null));
    }
}
