package vn.anlogistics.tms.order.application;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.order.domain.OrderPointStatus;
import vn.anlogistics.tms.order.domain.OrderPointType;
import vn.anlogistics.tms.order.domain.OrderStatus;
import vn.anlogistics.tms.order.domain.OrderType;
import vn.anlogistics.tms.order.infrastructure.OrderStore;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CodeGenerator;
import vn.anlogistics.tms.shared.CodePrefix;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.order.OrderCreated;

/**
 * Lõi tạo đơn trả hàng (BR-06): dùng chung cho {@code POST /orders/{id}/return} và {@code OrderApi}. Gọi trong giao
 * dịch của người gọi.
 */
@Component
class OrderReturnService {

    private final OrderStore store;
    private final SettingsApi settingsApi;
    private final CodeGenerator codeGenerator;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    OrderReturnService(
            OrderStore store,
            SettingsApi settingsApi,
            CodeGenerator codeGenerator,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events) {
        this.store = store;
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
        var original =
                store.findById(companyId, originalId).orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        String reason = OrderSupport.requireReason(settingsApi, companyId, "FAILED", reasonCode, reasonNote)
                .code();
        if (photoKeys == null || photoKeys.stream().noneMatch(k -> k != null && !k.isBlank())) {
            throw new BusinessRuleViolation(
                    ErrorCode.PROOF_REQUIRED,
                    List.of(new FieldViolation("photoKeys", "REQUIRED", "Đơn trả hàng bắt buộc có ít nhất một ảnh")));
        }

        var latest = OrderSupport.latestAttempts(store.findPoints(companyId, originalId));
        var returned = returnableDeliveries(original, latest);
        if (returned.isEmpty()) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION);
        }
        var pickups =
                latest.stream().filter(p -> p.type() == OrderPointType.PICKUP).toList();
        // Chỉ chép tổng khi trả nguyên đơn; trả một phần thì số lượng chưa biết (điều phối nhập sau)
        boolean wholeOrder = returned.size()
                        == latest.stream()
                                .filter(p -> p.type() == OrderPointType.DELIVERY)
                                .count()
                && returned.stream().noneMatch(p -> p.status() == OrderPointStatus.DONE_WITH_ISSUES);
        Instant now = Instant.now(clock);
        UUID returnId = ids.newId();
        String code = codeGenerator.next(companyId, CodePrefix.DH);
        var row = new OrderStore.OrderRow(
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
                originalId,
                null,
                null,
                false,
                reasonNote,
                now,
                now,
                0L);
        store.insertOrder(row, actorId);
        for (var p : reversePoints(returnId, returned, pickups)) {
            store.insertPoint(companyId, p, now, actorId);
        }
        events.publishEvent(new OrderCreated(
                ids.newId(),
                now,
                companyId,
                returnId,
                code,
                OrderType.RETURN.name(),
                row.customerId(),
                row.paperworkRequired(),
                row.paperworkReturnRequired()));
        events.publishEvent(new AuditRecord(
                companyId,
                "ORDER_RETURN_CREATED",
                "Order",
                returnId,
                null,
                new ReturnAudit(originalId, photoKeys),
                reason,
                reasonNote));
        return row;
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
