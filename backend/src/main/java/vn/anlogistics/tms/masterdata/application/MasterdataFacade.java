package vn.anlogistics.tms.masterdata.application;

import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.masterdata.MasterdataApi;
import vn.anlogistics.tms.masterdata.infrastructure.CustomerStore;
import vn.anlogistics.tms.masterdata.infrastructure.VehicleTypeStore;

/** Cài đặt {@link MasterdataApi} cho các phân hệ khác đọc danh mục (tab 1 bảng phụ thuộc). */
@Component
class MasterdataFacade implements MasterdataApi {

    private final VehicleTypeStore vehicleTypeStore;
    private final CustomerStore customerStore;

    MasterdataFacade(VehicleTypeStore vehicleTypeStore, CustomerStore customerStore) {
        this.vehicleTypeStore = vehicleTypeStore;
        this.customerStore = customerStore;
    }

    @Override
    public Optional<VehicleTypeInfo> findVehicleType(UUID companyId, UUID vehicleTypeId) {
        return vehicleTypeStore
                .findById(companyId, vehicleTypeId)
                .map(v -> new VehicleTypeInfo(
                        v.id(),
                        v.code(),
                        v.name(),
                        v.kind(),
                        v.payloadKg(),
                        v.grossWeightKg(),
                        v.volumeM3(),
                        v.palletCapacity(),
                        v.bodyType()));
    }

    @Override
    public Optional<CustomerProofRules> findCustomerProofRules(UUID companyId, UUID customerId) {
        return Optional.ofNullable(customerStore.findProofRules(companyId, customerId));
    }
}
