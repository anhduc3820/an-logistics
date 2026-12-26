package vn.anlogistics.tms.order.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.masterdata.MasterdataApi;
import vn.anlogistics.tms.order.domain.OrderPointStatus;
import vn.anlogistics.tms.order.domain.OrderPointType;
import vn.anlogistics.tms.order.domain.OrderStatusCalculator.OrderPointSnapshot;
import vn.anlogistics.tms.order.domain.OrderValidator;
import vn.anlogistics.tms.order.infrastructure.OrderStore;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.order.OrderPointInfo;

/** Hàm dùng chung của các use case đơn: kiểm tra BR-01/BR-02, dựng dòng, kiểm lý do. */
final class OrderSupport {

    private OrderSupport() {}

    static OrderValidator.ReferenceChecker checker(MasterdataApi masterdataApi, UUID companyId) {
        return new OrderValidator.ReferenceChecker() {
            @Override
            public boolean customerExists(UUID customerId) {
                return masterdataApi.customerExists(companyId, customerId);
            }

            @Override
            public boolean partyBelongsToCustomer(UUID partyId, UUID customerId) {
                return masterdataApi.partyBelongsToCustomer(companyId, partyId, customerId);
            }

            @Override
            public boolean contractBelongsToCustomer(UUID contractId, UUID customerId) {
                return masterdataApi.contractBelongsToCustomer(companyId, contractId, customerId);
            }

            @Override
            public boolean locationExists(UUID locationId) {
                return masterdataApi.locationExists(companyId, locationId);
            }
        };
    }

    /** Khách đã lưu trữ không nhận đơn mới hay mẫu định kỳ mới; đơn đang có vẫn sửa và chạy tiếp (Đ-77). */
    static void requireActiveCustomer(MasterdataApi masterdataApi, UUID companyId, UUID customerId) {
        if (masterdataApi.customerArchived(companyId, customerId)) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation(
                            "customerId", "CUSTOMER_ARCHIVED", "Khách hàng đã lưu trữ, không nhận đơn mới")));
        }
    }

    static void validate(
            MasterdataApi masterdataApi,
            UUID companyId,
            UUID customerId,
            @Nullable UUID contractId,
            List<CreateOrderUseCase.PointInput> points,
            List<CreateOrderUseCase.ItemInput> items) {
        var pointDrafts = points.stream()
                .map(p -> new OrderValidator.PointDraft(
                        p.seq(), p.type(), p.partyId(), p.locationId(), p.addressText(), p.windowFrom(), p.windowTo()))
                .toList();
        var itemDrafts = items.stream()
                .map(i -> new OrderValidator.ItemDraft(
                        i.seq(), i.name(), i.unit(), i.quantity(), i.weightKg(), i.volumeM3()))
                .toList();
        var violations = new ArrayList<>(OrderValidator.validate(
                customerId, contractId, pointDrafts, itemDrafts, checker(masterdataApi, companyId)));
        var ordered = points.stream()
                .sorted(Comparator.comparingInt(CreateOrderUseCase.PointInput::seq))
                .toList();
        for (int i = 0; i < ordered.size(); i++) {
            var point = ordered.get(i);
            violations.addAll(OrderValidator.checkCoordinates("points[" + i + "].", point.lat(), point.lng()));
        }
        if (!violations.isEmpty()) {
            throw new BusinessRuleViolation(ErrorCode.VALIDATION_FAILED, violations);
        }
    }

    static void requireNonNegative(
            String prefix,
            @Nullable BigDecimal weightKg,
            @Nullable BigDecimal volumeM3,
            @Nullable Integer packages,
            @Nullable Integer pallets) {
        var violations = OrderValidator.checkTotals(prefix, weightKg, volumeM3, packages, pallets);
        if (!violations.isEmpty()) {
            throw new BusinessRuleViolation(ErrorCode.VALIDATION_FAILED, violations);
        }
    }

    static List<OrderStore.OrderPointRow> pointRows(
            IdGenerator ids, UUID orderId, List<CreateOrderUseCase.PointInput> points) {
        List<OrderStore.OrderPointRow> rows = new ArrayList<>(points.size());
        for (var p : points) {
            rows.add(new OrderStore.OrderPointRow(
                    ids.newId(),
                    orderId,
                    p.seq(),
                    p.type(),
                    (short) 1,
                    null,
                    p.partyId(),
                    p.locationId(),
                    p.addressText(),
                    p.lat(),
                    p.lng(),
                    p.contactName(),
                    p.contactPhone(),
                    p.windowFrom(),
                    p.windowTo(),
                    OrderPointStatus.UNPLANNED,
                    null,
                    null));
        }
        return rows;
    }

    static List<OrderStore.OrderItemRow> itemRows(
            IdGenerator ids, UUID orderId, List<CreateOrderUseCase.ItemInput> items) {
        List<OrderStore.OrderItemRow> rows = new ArrayList<>(items.size());
        for (var i : items) {
            rows.add(new OrderStore.OrderItemRow(
                    ids.newId(),
                    orderId,
                    i.seq(),
                    i.sku(),
                    i.name(),
                    i.unit(),
                    i.quantity(),
                    i.weightKg(),
                    i.volumeM3()));
        }
        return rows;
    }

    static List<OrderPointSnapshot> snapshots(List<OrderStore.OrderPointRow> rows) {
        return rows.stream()
                .map(r -> new OrderPointSnapshot(r.seq(), r.type(), r.attemptNo(), r.status(), r.failureParty()))
                .toList();
    }

    /** Lý do bắt buộc, thuộc nhóm {@code group}, còn hoạt động → nếu không 422 {@code REASON_REQUIRED}. */
    static SettingsApi.ReasonCodeSummary requireReason(
            SettingsApi settingsApi,
            UUID companyId,
            String group,
            @Nullable String reasonCode,
            @Nullable String reasonNote) {
        if (reasonCode == null || reasonCode.isBlank()) {
            throw new BusinessRuleViolation(
                    ErrorCode.REASON_REQUIRED,
                    List.of(new FieldViolation("reasonCode", "REQUIRED", "Bắt buộc chọn lý do nhóm " + group)));
        }
        var reason = settingsApi.listActiveReasonCodes(companyId).stream()
                .filter(rc -> group.equals(rc.groupCode()) && rc.code().equals(reasonCode))
                .findFirst()
                .orElseThrow(() -> new BusinessRuleViolation(
                        ErrorCode.REASON_REQUIRED,
                        List.of(new FieldViolation(
                                "reasonCode",
                                "INVALID_REASON",
                                "Lý do không thuộc nhóm " + group + " hoặc đã lưu trữ"))));
        if (reason.requiresNote() && (reasonNote == null || reasonNote.isBlank())) {
            throw new BusinessRuleViolation(
                    ErrorCode.REASON_REQUIRED,
                    List.of(new FieldViolation("reasonNote", "REQUIRED", "Lý do này bắt buộc có ghi chú")));
        }
        return reason;
    }

    static OrderStore.OrderPointRow withId(OrderStore.OrderPointRow r, UUID id) {
        return new OrderStore.OrderPointRow(
                id,
                r.orderId(),
                r.seq(),
                r.type(),
                r.attemptNo(),
                r.previousPointId(),
                r.partyId(),
                r.locationId(),
                r.addressText(),
                r.lat(),
                r.lng(),
                r.contactName(),
                r.contactPhone(),
                r.windowFrom(),
                r.windowTo(),
                r.status(),
                r.tripId(),
                r.failureParty());
    }

    static OrderStore.OrderItemRow withId(OrderStore.OrderItemRow r, UUID id) {
        return new OrderStore.OrderItemRow(
                id, r.orderId(), r.seq(), r.sku(), r.name(), r.unit(), r.quantity(), r.weightKg(), r.volumeM3());
    }

    /** Các điểm ở lượt mới nhất, dạng mang trong {@code OrderCreated}/{@code OrderUpdated} (Đ-47). */
    static List<OrderPointInfo> pointInfos(List<OrderStore.OrderPointRow> points) {
        return latestAttempts(points).stream()
                .filter(p -> p.status() != OrderPointStatus.CANCELLED)
                .map(p -> new OrderPointInfo(
                        p.id(), p.type().name(), p.seq(), p.addressText(), p.windowFrom(), p.windowTo()))
                .toList();
    }

    /** Mỗi {@code seq} giữ lượt giao mới nhất, theo thứ tự {@code seq}. */
    static List<OrderStore.OrderPointRow> latestAttempts(List<OrderStore.OrderPointRow> points) {
        return points.stream()
                .filter(p -> points.stream().noneMatch(q -> q.seq() == p.seq() && q.attemptNo() > p.attemptNo()))
                .sorted(Comparator.comparingInt(OrderStore.OrderPointRow::seq))
                .toList();
    }

    /** Nội dung một điểm do người dùng nhập, đã chuẩn hoá để so sánh. */
    record PointContent(
            short seq,
            OrderPointType type,
            @Nullable UUID partyId,
            @Nullable UUID locationId,
            @Nullable String addressText,
            @Nullable Long lat,
            @Nullable Long lng,
            @Nullable String contactName,
            @Nullable String contactPhone,
            @Nullable Instant windowFrom,
            @Nullable Instant windowTo) {}

    record ItemContent(
            short seq,
            @Nullable String sku,
            @Nullable String name,
            @Nullable String unit,
            @Nullable BigDecimal quantity,
            @Nullable BigDecimal weightKg,
            @Nullable BigDecimal volumeM3) {}

    static PointContent content(OrderStore.OrderPointRow p) {
        return new PointContent(
                p.seq(),
                p.type(),
                p.partyId(),
                p.locationId(),
                text(p.addressText()),
                coordinate(p.lat()),
                coordinate(p.lng()),
                text(p.contactName()),
                text(p.contactPhone()),
                p.windowFrom(),
                p.windowTo());
    }

    static PointContent content(CreateOrderUseCase.PointInput p) {
        return new PointContent(
                p.seq(),
                p.type(),
                p.partyId(),
                p.locationId(),
                text(p.addressText()),
                coordinate(p.lat()),
                coordinate(p.lng()),
                text(p.contactName()),
                text(p.contactPhone()),
                p.windowFrom(),
                p.windowTo());
    }

    static ItemContent content(OrderStore.OrderItemRow i) {
        return new ItemContent(
                i.seq(),
                text(i.sku()),
                text(i.name()),
                text(i.unit()),
                number(i.quantity()),
                number(i.weightKg()),
                number(i.volumeM3()));
    }

    static ItemContent content(CreateOrderUseCase.ItemInput i) {
        return new ItemContent(
                i.seq(),
                text(i.sku()),
                text(i.name()),
                text(i.unit()),
                number(i.quantity()),
                number(i.weightKg()),
                number(i.volumeM3()));
    }

    private static @Nullable String text(@Nullable String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    /** Toạ độ so ở độ chính xác 1e-6 độ (cỡ 0,1 m). */
    private static @Nullable Long coordinate(@Nullable Double value) {
        return value == null ? null : Math.round(value * 1_000_000d);
    }

    private static @Nullable BigDecimal number(@Nullable BigDecimal value) {
        return value == null ? null : value.stripTrailingZeros();
    }
}
