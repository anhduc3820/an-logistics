package vn.anlogistics.tms.masterdata.application;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.masterdata.MasterdataApi;
import vn.anlogistics.tms.masterdata.domain.PeriodCalculator;
import vn.anlogistics.tms.masterdata.domain.PeriodType;
import vn.anlogistics.tms.masterdata.infrastructure.CarrierStore;
import vn.anlogistics.tms.masterdata.infrastructure.ContractStore;
import vn.anlogistics.tms.masterdata.infrastructure.CustomerStore;
import vn.anlogistics.tms.masterdata.infrastructure.LocationStore;
import vn.anlogistics.tms.masterdata.infrastructure.VehicleTypeStore;

/** Cài đặt {@link MasterdataApi} cho các phân hệ khác đọc danh mục (tab 1 bảng phụ thuộc). */
@Component
class MasterdataFacade implements MasterdataApi {

    private final VehicleTypeStore vehicleTypeStore;
    private final CustomerStore customerStore;
    private final ContractStore contractStore;
    private final LocationStore locationStore;
    private final CarrierStore carrierStore;

    MasterdataFacade(
            VehicleTypeStore vehicleTypeStore,
            CustomerStore customerStore,
            ContractStore contractStore,
            LocationStore locationStore,
            CarrierStore carrierStore) {
        this.carrierStore = carrierStore;
        this.vehicleTypeStore = vehicleTypeStore;
        this.customerStore = customerStore;
        this.contractStore = contractStore;
        this.locationStore = locationStore;
    }

    @Override
    public Optional<String> findCustomerName(UUID companyId, UUID customerId) {
        return customerStore.findCustomer(companyId, customerId).map(CustomerStore.CustomerRow::name);
    }

    @Override
    public Optional<String> findContractCode(UUID companyId, UUID contractId) {
        return contractStore.findById(companyId, contractId).map(ContractStore.ContractRow::code);
    }

    @Override
    public Optional<LocationInfo> findLocation(UUID companyId, UUID locationId) {
        return locationStore
                .findById(companyId, locationId)
                .map(l -> new LocationInfo(l.id(), l.addressText(), l.lat(), l.lng(), l.geofenceRadiusM()));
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

    @Override
    public boolean customerExists(UUID companyId, UUID customerId) {
        return customerStore.findCustomer(companyId, customerId).isPresent();
    }

    @Override
    public boolean customerArchived(UUID companyId, UUID customerId) {
        return customerStore
                .findCustomer(companyId, customerId)
                .filter(c -> c.archivedAt() != null)
                .isPresent();
    }

    @Override
    public boolean partyBelongsToCustomer(UUID companyId, UUID partyId, UUID customerId) {
        return customerStore.findParty(companyId, customerId, partyId).isPresent();
    }

    @Override
    public boolean contractBelongsToCustomer(UUID companyId, UUID contractId, UUID customerId) {
        return contractStore
                .findById(companyId, contractId)
                .map(c -> c.customerId().equals(customerId))
                .orElse(false);
    }

    @Override
    public boolean contractActiveOn(UUID companyId, UUID contractId, LocalDate date) {
        return contractStore
                .findById(companyId, contractId)
                .filter(c -> c.archivedAt() == null)
                .filter(c -> !date.isBefore(c.validFrom()))
                .filter(c -> c.validTo() == null || !date.isAfter(c.validTo()))
                .isPresent();
    }

    @Override
    public boolean locationExists(UUID companyId, UUID locationId) {
        return locationStore.findById(companyId, locationId).isPresent();
    }

    @Override
    public boolean carrierExists(UUID companyId, UUID carrierId) {
        return carrierStore
                .findById(companyId, carrierId)
                .filter(c -> c.archivedAt() == null)
                .isPresent();
    }

    @Override
    public Optional<ContractPeriodRule> findPeriodRule(UUID companyId, UUID contractId) {
        return contractStore
                .findById(companyId, contractId)
                .map(c -> new ContractPeriodRule(
                        c.id(),
                        c.customerId(),
                        c.periodType(),
                        c.periodAnchorDay(),
                        c.assignmentRule(),
                        c.statementTemplate()));
    }

    @Override
    public PeriodBounds calculatePeriod(LocalDate businessDate, String periodType, int anchorDay) {
        var bounds = PeriodCalculator.periodContaining(businessDate, PeriodType.parse(periodType), anchorDay);
        return new PeriodBounds(bounds.start(), bounds.end());
    }

    @Override
    public Optional<String> findLocationName(UUID companyId, UUID locationId) {
        return locationStore.findById(companyId, locationId).map(LocationStore.LocationRow::name);
    }

    @Override
    public Optional<String> findCarrierName(UUID companyId, UUID carrierId) {
        return carrierStore.findById(companyId, carrierId).map(CarrierStore.CarrierRow::name);
    }
}
