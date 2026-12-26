package vn.anlogistics.tms.order.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.order.OrderApi;
import vn.anlogistics.tms.order.domain.OrderLifecyclePolicy;
import vn.anlogistics.tms.order.domain.OrderPointStatus;
import vn.anlogistics.tms.order.domain.OrderPointType;
import vn.anlogistics.tms.order.domain.OrderStatus;
import vn.anlogistics.tms.order.domain.OrderType;
import vn.anlogistics.tms.order.infrastructure.OrderContentStore;
import vn.anlogistics.tms.order.infrastructure.OrderStore;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CodeGenerator;
import vn.anlogistics.tms.shared.CodePrefix;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.order.OrderCancelled;
import vn.anlogistics.tms.shared.events.order.OrderCreated;
import vn.anlogistics.tms.shared.events.order.OrderStatusChanged;
import vn.anlogistics.tms.shared.events.order.OrderUpdated;

/**
 * Lõi tạo đơn trả hàng (BR-06): dùng chung cho {@code POST /orders/{id}/return} và {@code OrderApi}. Gọi trong giao
 * dịch của người gọi.
 */
@Component
class OrderReturnService {

    private final OrderStore store;
    private final OrderContentStore contentStore;
    private final SettingsApi settingsApi;
    private final CodeGenerator codeGenerator;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;
    private final OrderStatusRecalculator recalculator;

    OrderReturnService(
            OrderStore store,
            OrderContentStore contentStore,
            SettingsApi settingsApi,
            CodeGenerator codeGenerator,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events,
            OrderStatusRecalculator recalculator) {
        this.recalculator = recalculator;
        this.store = store;
        this.contentStore = contentStore;
        this.settingsApi = settingsApi;
        this.codeGenerator = codeGenerator;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    OrderStore.OrderRow create(
            UUID companyId,
            UUID actorId,
            UUID originalId,
            @Nullable String reasonCode,
            @Nullable String reasonNote,
            @Nullable List<String> photoKeys) {
        // khoá đơn gốc: hai đơn trả tạo cùng lúc phải thấy nhau khi xét chép tổng
        var original = store.findByIdForUpdate(companyId, originalId)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        if (store.isPeriodLocked(companyId, originalId)) {
            throw new BusinessRuleViolation(ErrorCode.PERIOD_CLOSED);
        }
        String reason = OrderSupport.requireReason(settingsApi, companyId, "FAILED", reasonCode, reasonNote)
                .code();
        if (photoKeys == null || photoKeys.stream().noneMatch(k -> k != null && !k.isBlank())) {
            throw new BusinessRuleViolation(
                    ErrorCode.PROOF_REQUIRED,
                    List.of(new FieldViolation("photoKeys", "REQUIRED", "Đơn trả hàng bắt buộc có ít nhất một ảnh")));
        }

        var points = contentStore.findPoints(companyId, originalId);
        var latest = OrderSupport.latestAttempts(points);
        var returned = returnableDeliveries(original, latest);
        if (returned.isEmpty()) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION);
        }
        var pickups =
                latest.stream().filter(p -> p.type() == OrderPointType.PICKUP).toList();
        // Chỉ chép tổng khi trả nguyên đơn; đã giao hay đã trả một phần (kể cả ở lượt giao trước), hoặc không biết
        // xe chở phần nào, thì điều phối nhập sau (Đ-63)
        boolean wholeOrder = returned.size()
                        == latest.stream()
                                .filter(p -> p.type() == OrderPointType.DELIVERY)
                                .count()
                && points.stream()
                        .noneMatch(p -> p.type() == OrderPointType.DELIVERY
                                && (p.status() == OrderPointStatus.DONE
                                        || p.status() == OrderPointStatus.DONE_WITH_ISSUES))
                && !store.hasReturnOrder(companyId, originalId)
                && allGoodsTogether(pickups, returned);
        Instant now = Instant.now(clock);
        UUID returnId = ids.newId();
        String code = codeGenerator.next(companyId, CodePrefix.DH);
        var row = returnRow(original, returnId, companyId, code, wholeOrder, reasonNote, now);
        store.insertOrder(row, actorId);
        for (var p : reversePoints(returnId, returned, pickups)) {
            contentStore.insertPoint(companyId, p, now, actorId);
        }
        announce(companyId, row, new ReturnAudit(originalId, photoKeys), reason, reasonNote, now);
        return row;
    }

    OrderApi.OnBoardReturn createOnBoard(UUID companyId, OrderApi.OnBoardReturnRequest request) {
        UUID originalId = request.originalOrderId();
        var original = store.findByIdForUpdate(companyId, originalId)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        var latest = OrderSupport.latestAttempts(contentStore.findPoints(companyId, originalId));
        var origin = latest.stream()
                .filter(p -> p.type() == OrderPointType.PICKUP)
                .findFirst()
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION));
        var goodsAt = request.deliveryPointId() == null
                ? origin
                : latest.stream()
                        .filter(p -> p.id().equals(request.deliveryPointId()))
                        .findFirst()
                        .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION));

        var quantities = request.quantities();
        boolean whole = quantities == null
                && latest.stream()
                                .filter(p -> p.type() == OrderPointType.DELIVERY)
                                .count()
                        == 1;
        Instant now = Instant.now(clock);
        UUID returnId = ids.newId();
        var items = new ArrayList<OrderStore.OrderItemRow>();
        short seq = 1;
        for (var item : contentStore.findItems(companyId, originalId)) {
            BigDecimal quantity = quantities == null ? item.quantity() : quantities.get(item.id());
            if (quantity != null && quantity.signum() > 0) {
                items.add(new OrderStore.OrderItemRow(
                        ids.newId(),
                        returnId,
                        seq++,
                        item.sku(),
                        item.name(),
                        item.unit(),
                        quantity,
                        quantity.compareTo(item.quantity()) == 0 ? item.weightKg() : null,
                        quantity.compareTo(item.quantity()) == 0 ? item.volumeM3() : null));
            }
        }
        var row = returnRow(
                original, returnId, companyId, codeGenerator.next(companyId, CodePrefix.DH), whole, null, now);
        store.insertOrder(row, request.actorId());
        var pickup = flip(returnId, goodsAt, OrderPointType.PICKUP, (short) 1);
        var delivery = flip(returnId, origin, OrderPointType.DELIVERY, (short) 2);
        UUID elsewhere = request.deliveryLocationId();
        if (elsewhere != null) {
            delivery = new OrderStore.OrderPointRow(
                    delivery.id(),
                    returnId,
                    delivery.seq(),
                    delivery.type(),
                    delivery.attemptNo(),
                    null,
                    null,
                    elsewhere,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    OrderPointStatus.UNPLANNED,
                    null,
                    null);
        }
        contentStore.insertPoint(companyId, pickup, now, request.actorId());
        contentStore.insertPoint(companyId, delivery, now, request.actorId());
        contentStore.insertItems(companyId, items, now, request.actorId());
        announce(companyId, row, new ReturnAudit(originalId, List.of()), null, null, now);
        return new OrderApi.OnBoardReturn(returnId, pickup.id(), delivery.id());
    }

    void cancel(UUID companyId, UUID returnOrderId, UUID actorId) {
        var order = store.findByIdForUpdate(companyId, returnOrderId)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        if (order.status() == OrderStatus.CANCELLED) {
            return;
        }
        // tài xế đã giao đơn trả thì không đổi cách xử lý được nữa
        boolean delivered = contentStore.findPoints(companyId, returnOrderId).stream()
                .anyMatch(p -> p.type() == OrderPointType.DELIVERY
                        && (p.status() == OrderPointStatus.DONE
                                || p.status() == OrderPointStatus.DONE_WITH_ISSUES
                                || p.status() == OrderPointStatus.FAILED));
        if (delivered || !OrderLifecyclePolicy.canCancel(order.status(), false)) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION);
        }
        Instant now = Instant.now(clock);
        store.markCancelled(companyId, returnOrderId, order.version(), "OTHER", false, now, actorId);
        events.publishEvent(new OrderCancelled(ids.newId(), now, companyId, returnOrderId, "OTHER", false));
        events.publishEvent(new OrderStatusChanged(
                ids.newId(), now, companyId, returnOrderId, order.status().name(), OrderStatus.CANCELLED.name()));
        events.publishEvent(recalculator.completed(
                store.findById(companyId, returnOrderId).orElseThrow(),
                OrderStatus.CANCELLED,
                contentStore.findPoints(companyId, returnOrderId)));
        events.publishEvent(
                new AuditRecord(companyId, "ORDER_CANCELLED", "Order", returnOrderId, order, null, "OTHER", null));
    }

    void redeliver(UUID companyId, UUID orderId, UUID pointId, UUID actorId) {
        var order = store.findByIdForUpdate(companyId, orderId)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        var old = OrderSupport.latestAttempts(contentStore.findPoints(companyId, orderId)).stream()
                .filter(p -> p.id().equals(pointId) && p.type() == OrderPointType.DELIVERY)
                .findFirst()
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION));
        // BR-05: chỉ giao lại điểm đã giao thất bại hoặc có ngoại lệ (Đ-17), không phải điểm đang trong chuyến
        boolean finished = old.status() == OrderPointStatus.FAILED || old.status() == OrderPointStatus.DONE_WITH_ISSUES;
        if (order.status() == OrderStatus.CANCELLED || !finished) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION);
        }
        Instant now = Instant.now(clock);
        contentStore.insertPoint(
                companyId,
                new OrderStore.OrderPointRow(
                        ids.newId(),
                        orderId,
                        old.seq(),
                        old.type(),
                        (short) (old.attemptNo() + 1),
                        old.id(),
                        old.partyId(),
                        old.locationId(),
                        old.addressText(),
                        old.lat(),
                        old.lng(),
                        old.contactName(),
                        old.contactPhone(),
                        old.windowFrom(),
                        old.windowTo(),
                        OrderPointStatus.UNPLANNED,
                        null,
                        null),
                now,
                actorId);
        store.updateStatus(companyId, orderId, order.status(), now, actorId);
        recalculator.recalculate(companyId, orderId);
        events.publishEvent(new OrderUpdated(
                ids.newId(),
                now,
                companyId,
                orderId,
                "OTHER",
                order.code(),
                OrderSupport.pointInfos(contentStore.findPoints(companyId, orderId))));
        events.publishEvent(new AuditRecord(companyId, "ORDER_RESCHEDULED", "Order", orderId, order, null, null, null));
    }

    private OrderStore.OrderRow returnRow(
            OrderStore.OrderRow original,
            UUID returnId,
            UUID companyId,
            String code,
            boolean wholeOrder,
            @Nullable String notes,
            Instant now) {
        return new OrderStore.OrderRow(
                returnId,
                companyId,
                original.branchId(),
                code,
                OrderType.RETURN,
                original.customerId(),
                original.contractId(),
                original.customerRef(),
                original.sourceChannel(),
                original.requestedBy(),
                original.requestedAt(),
                original.requiredVehicleTypeId(),
                original.requiredBodyType(),
                original.cargoDescription(),
                wholeOrder ? original.totalWeightKg() : null,
                wholeOrder ? original.totalVolumeM3() : null,
                wholeOrder ? original.totalPackages() : null,
                wholeOrder ? original.totalPallets() : null,
                original.paperworkRequired(),
                original.paperworkReturnRequired(),
                OrderStatus.UNASSIGNED,
                null,
                original.id(),
                null,
                null,
                false,
                notes,
                now,
                now,
                0L);
    }

    private void announce(
            UUID companyId,
            OrderStore.OrderRow row,
            ReturnAudit audit,
            @Nullable String reason,
            @Nullable String note,
            Instant now) {
        events.publishEvent(new OrderCreated(
                ids.newId(),
                now,
                companyId,
                row.id(),
                row.code(),
                OrderType.RETURN.name(),
                row.customerId(),
                row.paperworkRequired(),
                row.paperworkReturnRequired(),
                OrderSupport.pointInfos(contentStore.findPoints(companyId, row.id()))));
        events.publishEvent(
                new AuditRecord(companyId, "ORDER_RETURN_CREATED", "Order", row.id(), null, audit, reason, note));
    }

    record ReturnAudit(UUID returnOfOrderId, List<String> photoKeys) {}

    /**
     * Điểm giao còn hàng phải trả (BR-06, Đ-17): giao thất bại hoặc có ngoại lệ; đơn huỷ muộn sau khi đã lấy hàng thì
     * mọi điểm chưa giao.
     */
    private static List<OrderStore.OrderPointRow> returnableDeliveries(
            OrderStore.OrderRow order, List<OrderStore.OrderPointRow> latest) {
        var deliveries = latest.stream().filter(p -> p.type() == OrderPointType.DELIVERY);
        if (order.status() != OrderStatus.CANCELLED) {
            return deliveries
                    .filter(p ->
                            p.status() == OrderPointStatus.FAILED || p.status() == OrderPointStatus.DONE_WITH_ISSUES)
                    .toList();
        }
        boolean goodsOnBoard = order.lateCancel()
                && latest.stream()
                        .anyMatch(p -> p.type() == OrderPointType.PICKUP
                                && (p.status() == OrderPointStatus.DONE
                                        || p.status() == OrderPointStatus.DONE_WITH_ISSUES));
        return goodsOnBoard
                ? deliveries.filter(p -> p.status() != OrderPointStatus.DONE).toList()
                : List.of();
    }

    /**
     * Đ-63 mục 8: dòng hàng không gắn theo điểm lấy, nên đơn nhiều điểm lấy chỉ biết số lượng khi mọi điểm đã lấy xong
     * trên cùng một chuyến. Lượt giao lại có thể đã sang chuyến khác nên cũng coi là không biết.
     */
    private static boolean allGoodsTogether(
            List<OrderStore.OrderPointRow> pickups, List<OrderStore.OrderPointRow> deliveries) {
        if (pickups.size() == 1) {
            return true;
        }
        return pickups.stream()
                        .allMatch(p ->
                                p.status() == OrderPointStatus.DONE || p.status() == OrderPointStatus.DONE_WITH_ISSUES)
                && pickups.stream()
                                .map(OrderStore.OrderPointRow::tripId)
                                .distinct()
                                .count()
                        == 1
                && deliveries.stream().allMatch(p -> p.attemptNo() == 1);
    }

    /** Đảo chiều: nơi giao còn hàng thành điểm lấy, nơi lấy cũ thành điểm giao; điểm lấy mới đứng trước (BR-02). */
    private List<OrderStore.OrderPointRow> reversePoints(
            UUID returnId, List<OrderStore.OrderPointRow> deliveries, List<OrderStore.OrderPointRow> pickups) {
        var result = new ArrayList<OrderStore.OrderPointRow>();
        short seq = 1;
        for (var d : deliveries) {
            result.add(flip(returnId, d, OrderPointType.PICKUP, seq++));
        }
        for (var p : pickups) {
            result.add(flip(returnId, p, OrderPointType.DELIVERY, seq++));
        }
        return result;
    }

    private OrderStore.OrderPointRow flip(UUID returnId, OrderStore.OrderPointRow src, OrderPointType type, short seq) {
        return new OrderStore.OrderPointRow(
                ids.newId(),
                returnId,
                seq,
                type,
                (short) 1,
                null,
                src.partyId(),
                src.locationId(),
                src.addressText(),
                src.lat(),
                src.lng(),
                src.contactName(),
                src.contactPhone(),
                null,
                null,
                OrderPointStatus.UNPLANNED,
                null,
                null);
    }
}
