package vn.anlogistics.tms.fleet.application;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.fleet.infrastructure.DriverLeaveStore;

public record DriverLeaveDto(
        UUID id,
        UUID driverId,
        LocalDate fromDate,
        LocalDate toDate,
        @Nullable String note,
        Instant createdAt,
        Instant updatedAt,
        long version) {

    public static DriverLeaveDto from(DriverLeaveStore.Row row) {
        return new DriverLeaveDto(
                row.id(),
                row.driverId(),
                row.fromDate(),
                row.toDate(),
                row.note(),
                row.createdAt(),
                row.updatedAt(),
                row.version());
    }
}
