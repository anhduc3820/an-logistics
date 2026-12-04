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
public class UpdateVehicleUseCase {

    public record Command(
            @Nullable UUID branchId,
            String plate,
            UUID vehicleTypeId,
            VehicleOwnership ownership,
            @Nullable BigDecimal payloadKg,
            @Nullable BigDecimal grossWeightKg,
            @Nullable UUID defaultDriverId,
            boolean archived,
            long version) {}

    private final CompanyContext context;
    private final MasterdataApi masterdata;
    private final VehicleStore store;
    private final ApplicationEventPublisher events;

    UpdateVehicleUseCase(
            CompanyContext context, MasterdataApi masterdata, VehicleStore store, ApplicationEventPublisher events) {
        this.context = context;
        this.masterdata = masterdata;
        this.store = store;
        this.events = events;
    }

    @Transactional
    @RequiresPermission(Permission.FLEET_WRITE)
    public VehicleDto handle(UUID id, Command cmd) {
        var companyId = context.requireCompanyId();
        var actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var before = store.findById(companyId, id).orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        var vehicleType = masterdata
                .findVehicleType(companyId, cmd.vehicleTypeId())
                .orElseThrow(() -> new BusinessRuleViolation(
                        ErrorCode.VALIDATION_FAILED,
                        List.of(new FieldViolation("vehicleTypeId", "INVALID_VEHICLE_TYPE", "Loại xe không tồn tại"))));
        if (!vehicleType.kind().equals(before.kind())) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation(
                            "vehicleTypeId",
                            "VEHICLE_KIND_MISMATCH",
                            "Không thể đổi sang loại xe khác nhóm (TRUCK/TRACTOR/TRAILER)")));
        }
        CreateVehicleUseCase.validatePositiveWeights(cmd.payloadKg(), cmd.grossWeightKg());
        var normalizedPlate = PlateNormalizer.normalize(cmd.plate());
        var after = store.update(
                companyId,
                id,
                actorId,
                new VehicleStore.UpdateInput(
                        cmd.branchId(),
                        cmd.plate().trim(),
                        normalizedPlate,
                        cmd.vehicleTypeId(),
                        cmd.ownership().name(),
                        cmd.payloadKg(),
                        cmd.grossWeightKg(),
                        cmd.defaultDriverId(),
                        cmd.archived(),
                        cmd.version()));
        events.publishEvent(new AuditRecord(
                companyId,
                "VEHICLE_UPDATED",
                "Vehicle",
                after.id(),
                Map.of(
                        "plate", before.plate(),
                        "vehicleTypeId", before.vehicleTypeId().toString(),
                        "archived", before.archivedAt() != null),
                Map.of(
                        "plate", after.plate(),
                        "vehicleTypeId", after.vehicleTypeId().toString(),
                        "archived", after.archivedAt() != null),
                null,
                null));
        return VehicleDto.from(after);
    }
}
