package vn.anlogistics.tms.order.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.BusinessTime;
import vn.anlogistics.tms.shared.FieldViolation;

/**
 * Thân tạo đơn của mẫu định kỳ (cột {@code template}, Đ-49). Khách và hợp đồng nằm ở cột riêng của mẫu. Khung giờ là
 * giờ trong ngày kèm lệch ngày so với ngày lấy hàng (giờ Việt Nam), để cùng một mẫu dùng cho mọi ngày.
 */
public record RecurringTemplate(
        @Nullable UUID branchId,
        OrderType type,
        @Nullable String customerRef,
        SourceChannel sourceChannel,
        @Nullable String requestedBy,
        @Nullable UUID requiredVehicleTypeId,
        @Nullable String requiredBodyType,
        @Nullable String cargoDescription,
        @Nullable BigDecimal totalWeightKg,
        @Nullable BigDecimal totalVolumeM3,
        @Nullable Integer totalPackages,
        @Nullable Integer totalPallets,
        @Nullable String notes,
        List<TemplatePoint> points,
        List<TemplateItem> items) {

    /** Thân JSON có thể thiếu trường; thiếu thì dùng mặc định để kiểm tra báo lỗi rõ thay vì ném NPE. */
    public RecurringTemplate {
        type = type == null ? OrderType.DELIVERY : type;
        sourceChannel = sourceChannel == null ? SourceChannel.OTHER : sourceChannel;
        points = points == null ? List.of() : List.copyOf(points);
        items = items == null ? List.of() : List.copyOf(items);
    }

    /** Giờ trong ngày và số ngày lệch so với ngày lấy hàng. */
    public record TemplateWindow(LocalTime time, int dayOffset) {

        public Instant at(LocalDate pickupDate) {
            return pickupDate
                    .plusDays(dayOffset)
                    .atTime(time)
                    .atZone(BusinessTime.BUSINESS_ZONE)
                    .toInstant();
        }
    }

    public record TemplatePoint(
            short seq,
            OrderPointType type,
            @Nullable UUID partyId,
            @Nullable UUID locationId,
            @Nullable String addressText,
            @Nullable Double lat,
            @Nullable Double lng,
            @Nullable String contactName,
            @Nullable String contactPhone,
            @Nullable TemplateWindow windowFrom,
            @Nullable TemplateWindow windowTo) {}

    public record TemplateItem(
            short seq,
            @Nullable String sku,
            String name,
            String unit,
            BigDecimal quantity,
            @Nullable BigDecimal weightKg,
            @Nullable BigDecimal volumeM3) {}

    /** Mẫu không sinh được đơn trả (đơn trả tạo từ đơn gốc, ORD-04) và điểm lấy đầu tiên phải rơi đúng ngày lấy. */
    public List<FieldViolation> checkShape() {
        var violations = new java.util.ArrayList<FieldViolation>();
        if (type == OrderType.RETURN) {
            violations.add(new FieldViolation("template.type", "RETURN_NOT_ALLOWED", "Mẫu định kỳ không tạo đơn trả"));
        }
        points.stream()
                .filter(p -> p.type() == OrderPointType.PICKUP)
                .findFirst()
                .map(TemplatePoint::windowFrom)
                .filter(w -> w.dayOffset() != 0)
                .ifPresent(w -> violations.add(new FieldViolation(
                        "template.points", "FIRST_PICKUP_DAY_OFFSET", "Điểm lấy đầu tiên phải ở ngày lấy hàng")));
        return violations;
    }
}
