package vn.anlogistics.tms.fleet.application;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.fleet.FleetApi;
import vn.anlogistics.tms.fleet.domain.AssignmentDocuments;
import vn.anlogistics.tms.fleet.domain.DocumentOwnerType;
import vn.anlogistics.tms.fleet.domain.LicenseClassMatcher;
import vn.anlogistics.tms.fleet.domain.LicenseScheme;
import vn.anlogistics.tms.fleet.infrastructure.ComplianceDocumentStore;
import vn.anlogistics.tms.fleet.infrastructure.ComplianceDocumentTypeStore;
import vn.anlogistics.tms.fleet.infrastructure.DriverLeaveStore;
import vn.anlogistics.tms.fleet.infrastructure.DriverStore;
import vn.anlogistics.tms.fleet.infrastructure.LicenseClassRuleStore;
import vn.anlogistics.tms.fleet.infrastructure.VehicleStore;
import vn.anlogistics.tms.identity.IdentityApi;
import vn.anlogistics.tms.masterdata.MasterdataApi;

/** Cài đặt {@link FleetApi} cho các phân hệ được phép gọi {@code fleet} (tab 1 bảng phụ thuộc). */
@Component
class FleetFacade implements FleetApi {

    private final VehicleStore vehicles;
    private final DriverStore drivers;
    private final DriverLeaveStore leaves;
    private final ComplianceDocumentStore documents;
    private final LicenseClassRuleStore licenseRules;
    private final ComplianceDocumentTypeStore documentTypes;
    private final MasterdataApi masterdata;
    private final IdentityApi identity;

    FleetFacade(
            VehicleStore vehicles,
            DriverStore drivers,
            DriverLeaveStore leaves,
            ComplianceDocumentStore documents,
            LicenseClassRuleStore licenseRules,
            ComplianceDocumentTypeStore documentTypes,
            MasterdataApi masterdata,
            IdentityApi identity) {
        this.vehicles = vehicles;
        this.drivers = drivers;
        this.leaves = leaves;
        this.documents = documents;
        this.licenseRules = licenseRules;
        this.documentTypes = documentTypes;
        this.masterdata = masterdata;
        this.identity = identity;
    }

    @Override
    public Optional<VehicleInfo> findVehicle(UUID companyId, UUID vehicleId) {
        return vehicles.findById(companyId, vehicleId).map(v -> info(companyId, v));
    }

    @Override
    public List<VehicleInfo> listVehicles(UUID companyId) {
        return vehicles.listActive(companyId).stream()
                .map(v -> info(companyId, v))
                .toList();
    }

    private VehicleInfo info(UUID companyId, VehicleStore.Row v) {
        var vt = masterdata.findVehicleType(companyId, v.vehicleTypeId()).orElse(null);
        var payload = v.payloadKg() != null ? v.payloadKg() : (vt == null ? null : vt.payloadKg());
        var gross = v.grossWeightKg() != null ? v.grossWeightKg() : (vt == null ? null : vt.grossWeightKg());
        return new VehicleInfo(
                v.id(),
                v.branchId(),
                v.plate(),
                v.plateNormalized(),
                v.kind(),
                v.vehicleTypeId(),
                payload,
                gross,
                v.availability(),
                v.defaultDriverId(),
                v.archivedAt() != null);
    }

    @Override
    public Optional<DriverInfo> findDriver(UUID companyId, UUID driverId) {
        return drivers.findById(companyId, driverId).map(FleetFacade::info);
    }

    @Override
    public List<DriverInfo> listDrivers(UUID companyId) {
        return drivers.listActive(companyId).stream().map(FleetFacade::info).toList();
    }

    private static DriverInfo info(DriverStore.Row d) {
        return new DriverInfo(
                d.id(), d.branchId(), d.userId(), d.status(), d.defaultVehicleId(), d.archivedAt() != null);
    }

    @Override
    public List<String> missingAssignmentDocuments(UUID companyId, UUID vehicleId, LocalDate lastDay) {
        var vehicle = vehicles.findById(companyId, vehicleId).orElse(null);
        if (vehicle == null) {
            return List.of();
        }
        var types = documentTypes.listAll(companyId).stream()
                .map(t -> new AssignmentDocuments.Type(
                        t.code(),
                        t.name(),
                        t.ownerType(),
                        t.hasExpiry(),
                        t.blocksAssignment(),
                        t.appliesToKinds(),
                        t.archivedAt() != null))
                .toList();
        var docs = documents.listByOwner(companyId, DocumentOwnerType.VEHICLE.name(), vehicleId, false).stream()
                .map(d -> new AssignmentDocuments.Doc(d.docType(), d.expiresOn()))
                .toList();
        return AssignmentDocuments.missing(vehicle.kind(), types, docs, lastDay);
    }

    @Override
    public Optional<String> findDriverName(UUID companyId, UUID driverId) {
        return drivers.findById(companyId, driverId)
                .flatMap(d -> identity.findUserProfile(companyId, d.userId()))
                .map(IdentityApi.UserProfile::fullName);
    }

    @Override
    public Optional<DriverContact> findDriverContact(UUID companyId, UUID userId) {
        return identity.findUserProfile(companyId, userId).map(p -> new DriverContact(p.fullName(), p.phone()));
    }

    @Override
    public boolean isDriverOnLeave(UUID companyId, UUID driverId, LocalDate fromDate, LocalDate toDate) {
        return leaves.hasOverlappingLeave(companyId, driverId, fromDate, toDate);
    }

    @Override
    public LicenseEligibility checkLicenseEligibility(
            UUID companyId,
            UUID driverId,
            UUID vehicleId,
            @Nullable UUID trailerId,
            LocalDate tripStartDate,
            LocalDate tripEndDate) {
        var vehicle = findVehicle(companyId, vehicleId).orElse(null);
        if (vehicle == null) {
            return new LicenseEligibility(false, "VEHICLE_NOT_FOUND", null);
        }
        var trailerSpec = resolveTrailer(companyId, trailerId, vehicle.kind());
        var driverDocs = documents.listByOwner(companyId, DocumentOwnerType.DRIVER.name(), driverId, false).stream()
                .filter(d -> "DRIVER_LICENSE".equals(d.docType()) && d.licenseScheme() != null)
                .map(d -> new LicenseClassMatcher.DriverLicense(
                        LicenseScheme.valueOf(d.licenseScheme()), d.licenseClasses(), d.expiresOn()))
                .toList();
        var result = LicenseClassMatcher.evaluate(
                new LicenseClassMatcher.VehicleSpec(
                        vehicle.kind(), vehicle.effectivePayloadKg(), vehicle.effectiveGrossWeightKg()),
                trailerSpec,
                driverDocs,
                tripStartDate,
                tripEndDate,
                licenseRules.listAll());
        return new LicenseEligibility(result.eligible(), result.reasonCode(), result.matchedClass());
    }

    @Override
    public List<String> requiredLicenseClasses(
            UUID companyId, UUID vehicleId, @Nullable UUID trailerId, LocalDate onDate) {
        var vehicle = findVehicle(companyId, vehicleId).orElse(null);
        if (vehicle == null) {
            return List.of();
        }
        var trailerSpec = resolveTrailer(companyId, trailerId, vehicle.kind());
        return LicenseClassMatcher.requiredClassesFor(
                new LicenseClassMatcher.VehicleSpec(
                        vehicle.kind(), vehicle.effectivePayloadKg(), vehicle.effectiveGrossWeightKg()),
                trailerSpec,
                onDate,
                licenseRules.listAll());
    }

    private LicenseClassMatcher.@Nullable TrailerSpec resolveTrailer(
            UUID companyId, @Nullable UUID trailerId, String primaryVehicleKind) {
        if (trailerId == null) {
            return null;
        }
        var trailer = findVehicle(companyId, trailerId).orElse(null);
        if (trailer == null) {
            return null;
        }
        boolean semiTrailer = "TRACTOR".equalsIgnoreCase(primaryVehicleKind);
        return new LicenseClassMatcher.TrailerSpec(semiTrailer, trailer.effectiveGrossWeightKg());
    }
}
