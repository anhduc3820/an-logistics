package vn.anlogistics.tms.masterdata.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.masterdata.domain.LatLng;
import vn.anlogistics.tms.masterdata.infrastructure.LocationStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** MDM-06: cập nhật địa điểm ({@code PUT /locations/{id}}). */
@Component
public class UpdateLocationUseCase {

    public record Command(
            UUID id,
            @Nullable UUID partyId,
            String name,
            String addressText,
            double lat,
            double lng,
            @Nullable Integer geofenceRadiusM,
            @Nullable String receivingHoursJson,
            @Nullable String contactName,
            @Nullable String contactPhone,
            @Nullable String accessNote,
            @Nullable String geocodeProvider,
            boolean archived,
            long expectedVersion) {}

    private final CompanyContext context;
    private final LocationStore store;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    UpdateLocationUseCase(CompanyContext context, LocationStore store, ApplicationEventPublisher events, Clock clock) {
        this.context = context;
        this.store = store;
        this.events = events;
        this.clock = clock;
    }

    @RequiresPermission(Permission.MASTERDATA_WRITE)
    @Transactional
    public ListLocationsUseCase.LocationView handle(Command cmd) {
        var companyId = context.requireCompanyId();
        var actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var existing = store.findById(companyId, cmd.id())
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND, List.of()));
        if (existing.version() != cmd.expectedVersion()) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT, List.of());
        }
        var point = new LatLng(cmd.lat(), cmd.lng());
        LatLng.validateGeofenceRadius(cmd.geofenceRadiusM());
        ReceivingHours.requireJson(cmd.receivingHoursJson());

        var now = clock.instant();
        Instant archivedAt = cmd.archived() ? (existing.archivedAt() == null ? now : existing.archivedAt()) : null;
        var updated = new LocationStore.LocationRow(
                existing.id(),
                companyId,
                cmd.partyId(),
                cmd.name().trim(),
                cmd.addressText().trim(),
                point.lat(),
                point.lng(),
                cmd.geofenceRadiusM(),
                cmd.receivingHoursJson(),
                cmd.contactName(),
                cmd.contactPhone(),
                cmd.accessNote(),
                cmd.geocodeProvider(),
                cmd.geocodeProvider() == null ? existing.geocodedAt() : now,
                archivedAt,
                existing.version() + 1);
        if (store.update(updated, cmd.expectedVersion(), now, actorId) == 0) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT, List.of());
        }
        events.publishEvent(new AuditRecord(
                companyId,
                "LOCATION_UPDATED",
                "Location",
                existing.id(),
                Map.of("name", existing.name(), "archived", existing.archivedAt() != null),
                Map.of("name", updated.name(), "archived", archivedAt != null),
                null,
                null));
        return ListLocationsUseCase.LocationView.from(updated);
    }
}
