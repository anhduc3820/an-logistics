package vn.anlogistics.tms.fleet.application;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.fleet.infrastructure.DriverStore;
import vn.anlogistics.tms.identity.IdentityApi;

public record DriverDto(
        UUID id,
        @Nullable UUID branchId,
        UUID userId,
        @Nullable String fullName,
        @Nullable String phone,
        boolean userActive,
        @Nullable String employeeCode,
        String status,
        @Nullable String statusNote,
        @Nullable UUID defaultVehicleId,
        @Nullable Instant archivedAt,
        Instant createdAt,
        Instant updatedAt,
        long version) {

    public static DriverDto from(DriverStore.Row row, IdentityApi.@Nullable UserProfile profile) {
        return new DriverDto(
                row.id(),
                row.branchId(),
                row.userId(),
                profile == null ? null : profile.fullName(),
                profile == null ? null : profile.phone(),
                profile != null && profile.active(),
                row.employeeCode(),
                row.status(),
                row.statusNote(),
                row.defaultVehicleId(),
                row.archivedAt(),
                row.createdAt(),
                row.updatedAt(),
                row.version());
    }
}
