package vn.anlogistics.tms.fleet.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.fleet.infrastructure.VehicleStore;

public record VehicleDto(
        UUID id,
        @Nullable UUID branchId,
        String plate,
        String plateNormalized,
        String kind,
        UUID vehicleTypeId,
        String ownership,
        @Nullable BigDecimal payloadKg,
        @Nullable BigDecimal grossWeightKg,
        @Nullable UUID defaultDriverId,
        String availability,
        @Nullable String availabilityNote,
        @Nullable Instant archivedAt,
        Instant createdAt,
        Instant updatedAt,
        long version) {

    public static VehicleDto from(VehicleStore.Row row) {
        return new VehicleDto(
                row.id(),
                row.branchId(),
                row.plate(),
                row.plateNormalized(),
                row.kind(),
                row.vehicleTypeId(),
                row.ownership(),
                row.payloadKg(),
                row.grossWeightKg(),
                row.defaultDriverId(),
                row.availability(),
                row.availabilityNote(),
                row.archivedAt(),
                row.createdAt(),
                row.updatedAt(),
                row.version());
    }
}
