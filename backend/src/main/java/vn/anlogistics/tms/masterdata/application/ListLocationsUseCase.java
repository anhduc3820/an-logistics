package vn.anlogistics.tms.masterdata.application;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.masterdata.infrastructure.LocationStore;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.PageResult;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** MDM-06: danh sách địa điểm ({@code GET /locations}). */
@Component
public class ListLocationsUseCase {

    public record LocationView(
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
            @Nullable Instant geocodedAt,
            @Nullable Instant archivedAt,
            long version) {

        static LocationView from(LocationStore.LocationRow l) {
            return new LocationView(
                    l.id(),
                    l.partyId(),
                    l.name(),
                    l.addressText(),
                    l.lat(),
                    l.lng(),
                    l.geofenceRadiusM(),
                    l.receivingHoursJson(),
                    l.contactName(),
                    l.contactPhone(),
                    l.accessNote(),
                    l.geocodeProvider(),
                    l.geocodedAt(),
                    l.archivedAt(),
                    l.version());
        }
    }

    private final CompanyContext context;
    private final LocationStore store;

    ListLocationsUseCase(CompanyContext context, LocationStore store) {
        this.context = context;
        this.store = store;
    }

    @RequiresPermission(Permission.MASTERDATA_READ)
    public PageResult<LocationView> handle(
            @Nullable UUID partyId, @Nullable String search, boolean includeArchived, int page, int size) {
        var result = store.list(context.requireCompanyId(), partyId, search, includeArchived, page, size);
        return new PageResult<>(
                result.items().stream().map(LocationView::from).toList(), result.page(), result.size(), result.total());
    }
}
