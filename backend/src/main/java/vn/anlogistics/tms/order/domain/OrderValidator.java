package vn.anlogistics.tms.order.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.NumericColumn;

/**
 * Kiểm tra quy tắc miền của đơn hàng theo BR-01 (một khách hàng, bên gửi/nhận thuộc khách đó hoặc địa chỉ nhập tay,
 * hợp đồng tuỳ chọn) và BR-02 (≥ 1 điểm lấy, ≥ 1 điểm giao, lấy trước giao, {@code windowFrom < windowTo}).
 */
public final class OrderValidator {

    private OrderValidator() {}

    public record PointDraft(
            short seq,
            OrderPointType type,
            @Nullable UUID partyId,
            @Nullable UUID locationId,
            @Nullable String addressText,
            @Nullable Instant windowFrom,
            @Nullable Instant windowTo) {}

    public record ItemDraft(
            short seq,
            String name,
            String unit,
            BigDecimal quantity,
            @Nullable BigDecimal weightKg,
            @Nullable BigDecimal volumeM3) {}

    public interface ReferenceChecker {
        boolean customerExists(UUID customerId);

        boolean partyBelongsToCustomer(UUID partyId, UUID customerId);

        boolean contractBelongsToCustomer(UUID contractId, UUID customerId);

        boolean locationExists(UUID locationId);
    }

    /** Tổng khối lượng, thể tích, số kiện, pallet không được âm (số âm làm lọt BR-03). */
    public static List<FieldViolation> checkTotals(
            String prefix,
            @Nullable BigDecimal weightKg,
            @Nullable BigDecimal volumeM3,
            @Nullable Integer packages,
            @Nullable Integer pallets) {
        var violations = new ArrayList<FieldViolation>();
        if (weightKg != null && weightKg.signum() < 0) {
            violations.add(new FieldViolation(prefix + "weightKg", "NON_NEGATIVE", "Khối lượng không được âm"));
        }
        checkFits(violations, prefix + "weightKg", weightKg, NumericColumn.WEIGHT_KG);
        checkFits(violations, prefix + "volumeM3", volumeM3, NumericColumn.VOLUME_OR_QUANTITY);
        if (volumeM3 != null && volumeM3.signum() < 0) {
            violations.add(new FieldViolation(prefix + "volumeM3", "NON_NEGATIVE", "Thể tích không được âm"));
        }
        if (packages != null && packages < 0) {
            violations.add(new FieldViolation(prefix + "packages", "NON_NEGATIVE", "Số kiện không được âm"));
        }
        if (pallets != null && pallets < 0) {
            violations.add(new FieldViolation(prefix + "pallets", "NON_NEGATIVE", "Số pallet không được âm"));
        }
        return violations;
    }

    private static void checkFits(
            List<FieldViolation> violations, String field, @Nullable BigDecimal value, NumericColumn column) {
        if (!column.fits(value)) {
            violations.add(new FieldViolation(field, "TOO_LARGE", "Giá trị quá lớn"));
        }
    }

    /** Toạ độ ghim trên bản đồ phải đủ cặp (Đ-77) và nằm trong giới hạn WGS84, như danh mục địa điểm (Đ-76). */
    public static List<FieldViolation> checkCoordinates(String prefix, @Nullable Double lat, @Nullable Double lng) {
        var violations = new ArrayList<FieldViolation>();
        if (lat != null && !(lat >= -90 && lat <= 90)) { // NaN cũng rơi vào đây
            violations.add(new FieldViolation(prefix + "lat", "INVALID_LAT", "Vĩ độ phải nằm trong khoảng -90..90"));
        }
        if (lng != null && !(lng >= -180 && lng <= 180)) {
            violations.add(
                    new FieldViolation(prefix + "lng", "INVALID_LNG", "Kinh độ phải nằm trong khoảng -180..180"));
        }
        if ((lat == null) != (lng == null)) {
            violations.add(new FieldViolation(
                    prefix + (lat == null ? "lat" : "lng"),
                    "COORDINATE_PAIR_REQUIRED",
                    "Toạ độ phải có đủ vĩ độ và kinh độ"));
        }
        return violations;
    }

    public static List<FieldViolation> validate(
            @Nullable UUID customerId,
            @Nullable UUID contractId,
            List<PointDraft> points,
            List<ItemDraft> items,
            ReferenceChecker refs) {
        var violations = new ArrayList<FieldViolation>();

        // BR-01: đúng một khách hàng; hợp đồng tuỳ chọn nhưng phải thuộc khách hàng đó
        if (customerId == null || !refs.customerExists(customerId)) {
            violations.add(new FieldViolation("customerId", "INVALID_CUSTOMER", "Khách hàng không tồn tại"));
        } else if (contractId != null && !refs.contractBelongsToCustomer(contractId, customerId)) {
            violations.add(new FieldViolation(
                    "contractId", "CONTRACT_CUSTOMER_MISMATCH", "Hợp đồng không thuộc khách hàng đã chọn"));
        }

        // BR-02: ít nhất 1 điểm lấy và 1 điểm giao
        if (points.isEmpty()) {
            violations.add(
                    new FieldViolation("points", "MIN_POINTS", "Đơn hàng phải có ít nhất 1 điểm lấy và 1 điểm giao"));
        } else {
            boolean hasPickup = false;
            boolean hasDelivery = false;
            int minPickupSeq = Integer.MAX_VALUE;
            int maxPickupSeq = Integer.MIN_VALUE;
            int minDeliverySeq = Integer.MAX_VALUE;
            int maxDeliverySeq = Integer.MIN_VALUE;

            List<PointDraft> ordered = points.stream()
                    .sorted(Comparator.comparingInt(PointDraft::seq))
                    .toList();

            for (int i = 0; i < ordered.size(); i++) {
                PointDraft p = ordered.get(i);
                String prefix = "points[" + i + "]";

                if (p.type() == OrderPointType.PICKUP) {
                    hasPickup = true;
                    minPickupSeq = Math.min(minPickupSeq, p.seq());
                    maxPickupSeq = Math.max(maxPickupSeq, p.seq());
                } else {
                    hasDelivery = true;
                    minDeliverySeq = Math.min(minDeliverySeq, p.seq());
                    maxDeliverySeq = Math.max(maxDeliverySeq, p.seq());
                }

                // BR-01: bên gửi/nhận phải thuộc khách hàng hoặc là địa chỉ nhập tay
                boolean hasManualAddress =
                        p.addressText() != null && !p.addressText().isBlank();
                if (p.partyId() != null) {
                    if (customerId != null && !refs.partyBelongsToCustomer(p.partyId(), customerId)) {
                        violations.add(new FieldViolation(
                                prefix + ".partyId",
                                "PARTY_CUSTOMER_MISMATCH",
                                "Bên gửi/nhận không thuộc khách hàng của đơn"));
                    }
                } else if (p.locationId() == null && !hasManualAddress) {
                    violations.add(new FieldViolation(
                            prefix + ".addressText",
                            "ADDRESS_REQUIRED",
                            "Điểm phải chọn bên gửi/nhận, địa điểm hoặc nhập địa chỉ"));
                }

                if (p.locationId() != null && !refs.locationExists(p.locationId())) {
                    violations.add(
                            new FieldViolation(prefix + ".locationId", "LOCATION_NOT_FOUND", "Địa điểm không tồn tại"));
                }

                // BR-02: window_from < window_to
                if (p.windowFrom() != null
                        && p.windowTo() != null
                        && !p.windowFrom().isBefore(p.windowTo())) {
                    violations.add(new FieldViolation(
                            prefix + ".windowTo",
                            "INVALID_TIME_WINDOW",
                            "Thời điểm kết thúc khung giờ phải sau thời điểm bắt đầu"));
                }
            }

            if (!hasPickup) {
                violations.add(new FieldViolation("points", "PICKUP_REQUIRED", "Đơn hàng phải có ít nhất 1 điểm lấy"));
            }
            if (!hasDelivery) {
                violations.add(
                        new FieldViolation("points", "DELIVERY_REQUIRED", "Đơn hàng phải có ít nhất 1 điểm giao"));
            }
            if (hasPickup && hasDelivery && (minPickupSeq >= minDeliverySeq || maxPickupSeq >= maxDeliverySeq)) {
                violations.add(new FieldViolation(
                        "points", "PICKUP_BEFORE_DELIVERY", "Điểm lấy hàng phải đứng trước điểm giao hàng"));
            }
        }

        // Đ-35: seq là khoá đối chiếu khi sửa đơn nên không được trùng
        if (points.stream().map(PointDraft::seq).distinct().count() != points.size()) {
            violations.add(new FieldViolation("points", "DUPLICATE_SEQ", "Thứ tự điểm không được trùng"));
        }
        if (items.stream().map(ItemDraft::seq).distinct().count() != items.size()) {
            violations.add(new FieldViolation("items", "DUPLICATE_SEQ", "Thứ tự dòng hàng không được trùng"));
        }

        for (int i = 0; i < items.size(); i++) {
            ItemDraft item = items.get(i);
            String prefix = "items[" + i + "]";
            if (item.quantity() == null || item.quantity().compareTo(BigDecimal.ZERO) <= 0) {
                violations.add(
                        new FieldViolation(prefix + ".quantity", "POSITIVE_REQUIRED", "Số lượng phải lớn hơn 0"));
            }
            checkFits(violations, prefix + ".quantity", item.quantity(), NumericColumn.VOLUME_OR_QUANTITY);
            checkFits(violations, prefix + ".weightKg", item.weightKg(), NumericColumn.WEIGHT_KG);
            checkFits(violations, prefix + ".volumeM3", item.volumeM3(), NumericColumn.VOLUME_OR_QUANTITY);
            if (item.weightKg() != null && item.weightKg().compareTo(BigDecimal.ZERO) < 0) {
                violations.add(new FieldViolation(prefix + ".weightKg", "NON_NEGATIVE", "Khối lượng không được âm"));
            }
            if (item.volumeM3() != null && item.volumeM3().compareTo(BigDecimal.ZERO) < 0) {
                violations.add(new FieldViolation(prefix + ".volumeM3", "NON_NEGATIVE", "Thể tích không được âm"));
            }
        }

        return List.copyOf(violations);
    }
}
