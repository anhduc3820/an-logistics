package vn.anlogistics.tms.masterdata;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Giao diện công khai duy nhất của phân hệ masterdata cho phân hệ khác (tab 1 § Cấu trúc bên trong một phân hệ). */
public interface MasterdataApi {

    record VehicleTypeInfo(
            UUID id,
            String code,
            String name,
            String kind,
            @Nullable BigDecimal payloadKg,
            @Nullable BigDecimal grossWeightKg,
            @Nullable BigDecimal volumeM3,
            @Nullable Short palletCapacity,
            @Nullable String bodyType) {}

    Optional<VehicleTypeInfo> findVehicleType(UUID companyId, UUID vehicleTypeId);
}
