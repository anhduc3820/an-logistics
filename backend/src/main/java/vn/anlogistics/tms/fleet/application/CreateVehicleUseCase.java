package vn.anlogistics.tms.fleet.application;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.fleet.domain.PlateNormalizer;
import vn.anlogistics.tms.fleet.domain.VehicleOwnership;
import vn.anlogistics.tms.fleet.infrastructure.VehicleStore;
import vn.anlogistics.tms.masterdata.MasterdataApi;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

@Component
public class CreateVehicleUseCase {

    public record Command(
            @Nullable UUID branchId,
            String plate,
            UUID vehicleTypeId,
            VehicleOwnership ownership,
            @Nullable BigDecimal payloadKg,
            @Nullable BigDecimal grossWeightKg,
            @Nullable UUID defaultDriverId) {}

    private final CompanyContext context;
    private final MasterdataApi masterdata;
    private final VehicleStore store;
    private final ApplicationEventPublisher events;

    CreateVehicleUseCase(
            CompanyContext context, MasterdataApi masterdata, VehicleStore store, ApplicationEventPublisher events) {
        this.context = context;
        this.masterdata = masterdata;
        this.store = store;
        this.events = events;
    }

    @Transactional
    @RequiresPermission(Permission.FLEET_WRITE)
    public VehicleDto handle(Command cmd) {
        var companyId = context.requireCompanyId();
        var actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var vehicleType = masterdata
                .findVehicleType(companyId, cmd.vehicleTypeId())
                .orElseThrow(() -> new BusinessRuleViolation(
                        ErrorCode.VALIDATION_FAILED,
                        List.of(new FieldViolation("vehicleTypeId", "INVALID_VEHICLE_TYPE", "Loại xe không tồn tại"))));
        validatePositiveWeights(cmd.payloadKg(), cmd.grossWeightKg());
        var normalizedPlate = PlateNormalizer.normalize(cmd.plate());
        var row = store.create(
                companyId,
                actorId,
                new VehicleStore.CreateInput(
                        cmd.branchId(),
                        cmd.plate().trim(),
                        normalizedPlate,
                        vehicleType.kind(),
                        cmd.vehicleTypeId(),
                        cmd.ownership().name(),
                        cmd.payloadKg(),
                        cmd.grossWeightKg(),
                        cmd.defaultDriverId()));
        events.publishEvent(new AuditRecord(
                companyId,
                "VEHICLE_CREATED",
                "Vehicle",
                row.id(),
                null,
                Map.of(
                        "plate", row.plate(),
                        "kind", row.kind(),
                        "vehicleTypeId", row.vehicleTypeId().toString(),
                        "ownership", row.ownership()),
                null,
                null));
        return VehicleDto.from(row);
    }

    static void validatePositiveWeights(@Nullable BigDecimal payloadKg, @Nullable BigDecimal grossWeightKg) {
        if (payloadKg != null && payloadKg.signum() <= 0) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation("payloadKg", "MUST_BE_POSITIVE", "Tải trọng phải lớn hơn 0")));
        }
        if (grossWeightKg != null && grossWeightKg.signum() <= 0) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation(
                            "grossWeightKg", "MUST_BE_POSITIVE", "Khối lượng toàn bộ phải lớn hơn 0")));
        }
    }
}
