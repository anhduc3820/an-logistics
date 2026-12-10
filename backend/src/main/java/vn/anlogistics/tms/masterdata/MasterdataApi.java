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

    record CustomerProofRules(
            UUID customerId,
            short pickupMinPhotos,
            short deliveryMinPhotos,
            boolean signatureRequired,
            boolean documentPhotoRequired,
            boolean recipientNameRequired,
            boolean paperworkRequired,
            boolean paperworkReturnRequired,
            boolean noShare,
            @Nullable Short photoRetentionMonths) {}

    record LocationInfo(
            UUID id,
            String addressText,
            double lat,
            double lng,
            @Nullable Integer geofenceRadiusM) {}

    /** Tên khách hàng (người thuê vận tải trên giấy vận tải, Đ-18). */
    Optional<String> findCustomerName(UUID companyId, UUID customerId);

    /** Số hợp đồng (Đ-18). */
    Optional<String> findContractCode(UUID companyId, UUID contractId);

    Optional<LocationInfo> findLocation(UUID companyId, UUID locationId);

    Optional<VehicleTypeInfo> findVehicleType(UUID companyId, UUID vehicleTypeId);

    Optional<CustomerProofRules> findCustomerProofRules(UUID companyId, UUID customerId);

    boolean customerExists(UUID companyId, UUID customerId);

    boolean partyBelongsToCustomer(UUID companyId, UUID partyId, UUID customerId);

    boolean contractBelongsToCustomer(UUID companyId, UUID contractId, UUID customerId);

    boolean locationExists(UUID companyId, UUID locationId);

    /** Nhà xe còn dùng (chưa lưu trữ), cho chuyến thuê ngoài (DSP-05). */
    boolean carrierExists(UUID companyId, UUID carrierId);
}
