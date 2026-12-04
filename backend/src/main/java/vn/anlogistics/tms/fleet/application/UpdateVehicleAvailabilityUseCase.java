package vn.anlogistics.tms.fleet.application;

import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.fleet.domain.VehicleAvailability;
import vn.anlogistics.tms.fleet.infrastructure.VehicleStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

@Component
public class UpdateVehicleAvailabilityUseCase {

    public record Command(
            VehicleAvailability availability, @Nullable String note, long version) {}

    private final CompanyContext context;
    private final VehicleStore store;
    private final ApplicationEventPublisher events;

    UpdateVehicleAvailabilityUseCase(CompanyContext context, VehicleStore store, ApplicationEventPublisher events) {
        this.context = context;
        this.store = store;
        this.events = events;
    }

    @Transactional
    @RequiresPermission(Permission.FLEET_STATUS)
    public VehicleDto handle(UUID id, Command cmd) {
        var companyId = context.requireCompanyId();
        var actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var before = store.findById(companyId, id).orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        var after = store.updateAvailability(
                companyId, id, actorId, cmd.availability().name(), cmd.note(), cmd.version());
        events.publishEvent(new AuditRecord(
                companyId,
                "VEHICLE_AVAILABILITY_CHANGED",
                "Vehicle",
                after.id(),
                Map.of("availability", before.availability()),
                Map.of("availability", after.availability()),
                null,
                cmd.note()));
        return VehicleDto.from(after);
    }
}
