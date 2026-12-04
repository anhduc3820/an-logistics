package vn.anlogistics.tms.masterdata.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.masterdata.infrastructure.VehicleTypeStore;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** MDM-01: danh sách loại xe ({@code GET /vehicle-types}). */
@Component
public class ListVehicleTypesUseCase {

    public record VehicleTypeView(
            UUID id,
            String code,
            String name,
            String kind,
            @Nullable BigDecimal payloadKg,
            @Nullable BigDecimal grossWeightKg,
            @Nullable BigDecimal volumeM3,
            @Nullable Short palletCapacity,
            @Nullable BigDecimal innerLengthM,
            @Nullable BigDecimal innerWidthM,
            @Nullable BigDecimal innerHeightM,
            @Nullable String bodyType,
            List<String> equipment,
            @Nullable Instant archivedAt,
            long version) {

        static VehicleTypeView from(VehicleTypeStore.VehicleTypeRow r) {
            return new VehicleTypeView(
                    r.id(),
                    r.code(),
                    r.name(),
                    r.kind(),
                    r.payloadKg(),
                    r.grossWeightKg(),
                    r.volumeM3(),
                    r.palletCapacity(),
                    r.innerLengthM(),
                    r.innerWidthM(),
                    r.innerHeightM(),
                    r.bodyType(),
                    r.equipment(),
                    r.archivedAt(),
                    r.version());
        }
    }

    private final CompanyContext context;
    private final VehicleTypeStore store;

    ListVehicleTypesUseCase(CompanyContext context, VehicleTypeStore store) {
        this.context = context;
        this.store = store;
    }

    @RequiresPermission(Permission.MASTERDATA_READ)
    public List<VehicleTypeView> handle(boolean includeArchived) {
        return store.list(context.requireCompanyId(), includeArchived).stream()
                .map(VehicleTypeView::from)
                .toList();
    }
}
