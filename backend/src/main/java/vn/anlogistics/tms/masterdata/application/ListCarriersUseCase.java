package vn.anlogistics.tms.masterdata.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.masterdata.infrastructure.CarrierStore;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** MDM-07: danh sách nhà xe thuê ngoài ({@code GET /carriers}). */
@Component
public class ListCarriersUseCase {

    public record CarrierVehicleView(
            UUID id,
            String plate,
            String plateNormalized,
            @Nullable UUID vehicleTypeId) {}

    public record CarrierDriverView(
            UUID id, String fullName, @Nullable String phone) {}

    public record CarrierView(
            UUID id,
            String code,
            String name,
            @Nullable String taxCode,
            @Nullable String contactName,
            @Nullable String contactPhone,
            @Nullable Instant archivedAt,
            long version,
            List<CarrierVehicleView> vehicles,
            List<CarrierDriverView> drivers) {}

    private final CompanyContext context;
    private final CarrierStore store;

    ListCarriersUseCase(CompanyContext context, CarrierStore store) {
        this.context = context;
        this.store = store;
    }

    @RequiresPermission(Permission.MASTERDATA_READ)
    public List<CarrierView> handle(boolean includeArchived) {
        var companyId = context.requireCompanyId();
        return store.list(companyId, includeArchived).stream()
                .map(c -> toView(companyId, c))
                .toList();
    }

    CarrierView toView(UUID companyId, CarrierStore.CarrierRow c) {
        var vehicles = store.listVehicles(companyId, c.id()).stream()
                .map(v -> new CarrierVehicleView(v.id(), v.plate(), v.plateNormalized(), v.vehicleTypeId()))
                .toList();
        var drivers = store.listDrivers(companyId, c.id()).stream()
                .map(d -> new CarrierDriverView(d.id(), d.fullName(), d.phone()))
                .toList();
        return new CarrierView(
                c.id(),
                c.code(),
                c.name(),
                c.taxCode(),
                c.contactName(),
                c.contactPhone(),
                c.archivedAt(),
                c.version(),
                vehicles,
                drivers);
    }
}
