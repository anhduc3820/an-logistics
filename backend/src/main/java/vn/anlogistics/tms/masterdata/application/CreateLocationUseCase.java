package vn.anlogistics.tms.masterdata.application;

import java.time.Clock;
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
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** MDM-06: tạo địa điểm thường dùng ({@code POST /locations}). */
@Component
public class CreateLocationUseCase {

    public record Command(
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
            @Nullable String geocodeProvider) {}

    private final CompanyContext context;
    private final LocationStore store;
    private final IdGenerator ids;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    CreateLocationUseCase(
            CompanyContext context,
            LocationStore store,
            IdGenerator ids,
            ApplicationEventPublisher events,
            Clock clock) {
        this.context = context;
        this.store = store;
        this.ids = ids;
        this.events = events;
        this.clock = clock;
    }

    @RequiresPermission(Permission.MASTERDATA_WRITE)
    @Transactional
    public ListLocationsUseCase.LocationView handle(Command cmd) {
        var companyId = context.requireCompanyId();
        var actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var point = new LatLng(cmd.lat(), cmd.lng());
        LatLng.validateGeofenceRadius(cmd.geofenceRadiusM());
        ReceivingHours.requireJson(cmd.receivingHoursJson());

        var now = clock.instant();
        var row = new LocationStore.LocationRow(
                ids.newId(),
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
                cmd.geocodeProvider() == null ? null : now,
                null,
                0);
        store.insert(row, now, actorId);
        events.publishEvent(new AuditRecord(
                companyId, "LOCATION_CREATED", "Location", row.id(), null, Map.of("name", row.name()), null, null));
        return ListLocationsUseCase.LocationView.from(row);
    }
}
