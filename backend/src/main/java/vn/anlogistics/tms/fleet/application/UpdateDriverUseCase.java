package vn.anlogistics.tms.fleet.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.fleet.domain.DriverStatus;
import vn.anlogistics.tms.fleet.infrastructure.DriverStore;
import vn.anlogistics.tms.identity.IdentityApi;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.fleet.DriverAvailabilityChanged;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

@Component
public class UpdateDriverUseCase {

    public record Command(
            @Nullable UUID branchId,
            @Nullable String employeeCode,
            DriverStatus status,
            @Nullable String statusNote,
            @Nullable UUID defaultVehicleId,
            boolean archived,
            long version) {}

    private final CompanyContext context;
    private final IdentityApi identity;
    private final DriverStore store;
    private final ApplicationEventPublisher events;
    private final IdGenerator ids;
    private final Clock clock;

    UpdateDriverUseCase(
            CompanyContext context,
            IdentityApi identity,
            DriverStore store,
            ApplicationEventPublisher events,
            IdGenerator ids,
            Clock clock) {
        this.context = context;
        this.identity = identity;
        this.store = store;
        this.events = events;
        this.ids = ids;
        this.clock = clock;
    }

    @Transactional
    @RequiresPermission(Permission.FLEET_WRITE)
    public DriverDto handle(UUID id, Command cmd) {
        var companyId = context.requireCompanyId();
        var actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var before = store.findById(companyId, id).orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        var after = store.update(
                companyId,
                id,
                actorId,
                new DriverStore.UpdateInput(
                        cmd.branchId(),
                        cmd.employeeCode(),
                        cmd.status().name(),
                        cmd.statusNote(),
                        cmd.defaultVehicleId(),
                        cmd.archived(),
                        cmd.version()));
        events.publishEvent(new AuditRecord(
                companyId,
                "DRIVER_UPDATED",
                "Driver",
                after.id(),
                Map.of("status", before.status(), "archived", before.archivedAt() != null),
                Map.of("status", after.status(), "archived", after.archivedAt() != null),
                null,
                cmd.statusNote()));
        if (available(before) != available(after)) {
            events.publishEvent(new DriverAvailabilityChanged(
                    ids.newId(), Instant.now(clock), companyId, after.id(), after.userId(), available(after)));
        }
        var profile = identity.findUserProfile(companyId, after.userId()).orElse(null);
        return DriverDto.from(after, profile);
    }

    private static boolean available(DriverStore.Row driver) {
        return DriverStatus.ACTIVE.name().equals(driver.status()) && driver.archivedAt() == null;
    }
}
