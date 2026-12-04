package vn.anlogistics.tms.fleet.application;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.fleet.domain.DocumentOwnerType;
import vn.anlogistics.tms.fleet.infrastructure.ComplianceDocumentStore;
import vn.anlogistics.tms.fleet.infrastructure.VehicleStore;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

@Component
public class ListVehicleDocumentsUseCase {

    private final CompanyContext context;
    private final VehicleStore vehicles;
    private final ComplianceDocumentStore documents;

    ListVehicleDocumentsUseCase(CompanyContext context, VehicleStore vehicles, ComplianceDocumentStore documents) {
        this.context = context;
        this.vehicles = vehicles;
        this.documents = documents;
    }

    @Transactional(readOnly = true)
    @RequiresPermission(Permission.FLEET_READ)
    public List<ComplianceDocumentDto> handle(UUID vehicleId, boolean includeArchived) {
        var companyId = context.requireCompanyId();
        if (vehicles.findById(companyId, vehicleId).isEmpty()) {
            throw new BusinessRuleViolation(ErrorCode.NOT_FOUND);
        }
        return documents.listByOwner(companyId, DocumentOwnerType.VEHICLE.name(), vehicleId, includeArchived).stream()
                .map(ComplianceDocumentDto::from)
                .toList();
    }
}
