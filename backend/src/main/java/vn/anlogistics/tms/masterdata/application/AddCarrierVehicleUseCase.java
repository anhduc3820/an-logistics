package vn.anlogistics.tms.masterdata.application;

import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.masterdata.infrastructure.CarrierStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** MDM-07: thêm xe gợi ý của nhà xe thuê ngoài ({@code POST /carriers/{id}/vehicles}). */
@Component
public class AddCarrierVehicleUseCase {

    public record Command(
            UUID carrierId, String plate, @Nullable UUID vehicleTypeId) {}

    private final CompanyContext context;
    private final CarrierStore store;
    private final IdGenerator ids;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    AddCarrierVehicleUseCase(
            CompanyContext context,
            CarrierStore store,
            IdGenerator ids,
            ApplicationEventPublisher events,
            Clock clock) {
        this.context = context;
        this.store = store;
        this.ids = ids;
        this.events = events;
        this.clock = clock;
    }

    @RequiresPermission(Permission.CARRIER_WRITE)
    @Transactional
    public ListCarriersUseCase.CarrierVehicleView handle(Command cmd) {
        var companyId = context.requireCompanyId();
        var actorId = context.currentActor().map(Actor::userId).orElseThrow();
        store.findById(companyId, cmd.carrierId())
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND, List.of()));
        var plate = cmd.plate().trim();
        var normalized = plate.replaceAll("[\\s.-]+", "").toUpperCase(Locale.ROOT);
        var row = new CarrierStore.CarrierVehicleRow(
                ids.newId(), companyId, cmd.carrierId(), plate, normalized, cmd.vehicleTypeId(), null, 0);
        store.insertVehicle(row, clock.instant(), actorId);
        events.publishEvent(new AuditRecord(
                companyId,
                "CARRIER_VEHICLE_ADDED",
                "Carrier",
                cmd.carrierId(),
                null,
                Map.of("plate", normalized),
                null,
                null));
        return new ListCarriersUseCase.CarrierVehicleView(
                row.id(), row.plate(), row.plateNormalized(), row.vehicleTypeId());
    }
}
