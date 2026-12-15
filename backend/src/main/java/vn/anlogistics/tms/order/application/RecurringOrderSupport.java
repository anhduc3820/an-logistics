package vn.anlogistics.tms.order.application;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.masterdata.MasterdataApi;
import vn.anlogistics.tms.order.application.CreateOrderUseCase.CreateOrderCommand;
import vn.anlogistics.tms.order.domain.RecurringTemplate;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/** Hàm dùng chung của các use case mẫu đơn định kỳ: kiểm định nghĩa mẫu, dựng lệnh tạo đơn cho một ngày (ORD-06). */
final class RecurringOrderSupport {

    private RecurringOrderSupport() {}

    /** Lệnh tạo đơn của mẫu cho ngày lấy hàng {@code pickupDate}: cùng đường {@code OrderCreationService}. */
    static CreateOrderCommand toCommand(
            UUID customerId, @Nullable UUID contractId, RecurringTemplate t, LocalDate pickupDate) {
        var points = t.points().stream()
                .map(p -> new CreateOrderUseCase.PointInput(
                        p.seq(),
                        p.type(),
                        p.partyId(),
                        p.locationId(),
                        p.addressText(),
                        p.lat(),
                        p.lng(),
                        p.contactName(),
                        p.contactPhone(),
                        p.windowFrom() == null ? null : p.windowFrom().at(pickupDate),
                        p.windowTo() == null ? null : p.windowTo().at(pickupDate)))
                .toList();
        var items = t.items().stream()
                .map(i -> new CreateOrderUseCase.ItemInput(
                        i.seq(), i.sku(), i.name(), i.unit(), i.quantity(), i.weightKg(), i.volumeM3()))
                .toList();
        return new CreateOrderCommand(
                t.branchId(),
                t.type(),
                customerId,
                contractId,
                t.customerRef(),
                t.sourceChannel(),
                t.requestedBy(),
                null,
                t.requiredVehicleTypeId(),
                t.requiredBodyType(),
                t.cargoDescription(),
                t.totalWeightKg(),
                t.totalVolumeM3(),
                t.totalPackages(),
                t.totalPallets(),
                t.notes(),
                points,
                items);
    }

    /**
     * Kiểm định nghĩa mẫu: tên, thứ trong tuần, khoảng hiệu lực, hình dạng mẫu, rồi chạy BR-01/BR-02 trên một đơn mẫu
     * (ngày {@code validFrom}) để lỗi hiện ngay lúc lưu mẫu thay vì lúc sinh đơn.
     */
    static void validateDefinition(MasterdataApi masterdataApi, UUID companyId, RecurringViews.RecurringInput in) {
        var violations = new ArrayList<FieldViolation>();
        if (in.name().isBlank()) {
            violations.add(new FieldViolation("name", "REQUIRED", "Tên mẫu không được trống"));
        }
        Set<Integer> days = new TreeSet<>(in.weekdays());
        if (days.isEmpty() || days.stream().anyMatch(d -> d < 1 || d > 7)) {
            violations.add(new FieldViolation("weekdays", "INVALID_WEEKDAYS", "Chọn ít nhất một thứ, từ 1 đến 7"));
        }
        if (in.validTo() != null && in.validTo().isBefore(in.validFrom())) {
            violations.add(new FieldViolation("validTo", "INVALID_RANGE", "Ngày kết thúc trước ngày bắt đầu"));
        }
        violations.addAll(in.template().checkShape());
        if (!violations.isEmpty()) {
            throw new BusinessRuleViolation(ErrorCode.VALIDATION_FAILED, violations);
        }
        var sample = toCommand(in.customerId(), in.contractId(), in.template(), in.validFrom());
        OrderSupport.validate(
                masterdataApi, companyId, sample.customerId(), sample.contractId(), sample.points(), sample.items());
        OrderSupport.requireNonNegative(
                "template.total.",
                sample.totalWeightKg(),
                sample.totalVolumeM3(),
                sample.totalPackages(),
                sample.totalPallets());
    }
}
