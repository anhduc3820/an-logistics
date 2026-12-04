package vn.anlogistics.tms.fleet.application;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.fleet.domain.DocumentOwnerType;
import vn.anlogistics.tms.fleet.infrastructure.ComplianceDocumentStore;
import vn.anlogistics.tms.fleet.infrastructure.DriverStore;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

@Component
public class ListDriverDocumentsUseCase {

    private final CompanyContext context;
    private final DriverStore drivers;
    private final ComplianceDocumentStore documents;

    ListDriverDocumentsUseCase(CompanyContext context, DriverStore drivers, ComplianceDocumentStore documents) {
        this.context = context;
        this.drivers = drivers;
        this.documents = documents;
    }

    @Transactional(readOnly = true)
    @RequiresPermission(Permission.FLEET_READ)
    public List<ComplianceDocumentDto> handle(UUID driverId, boolean includeArchived) {
        var companyId = context.requireCompanyId();
        if (drivers.findById(companyId, driverId).isEmpty()) {
            throw new BusinessRuleViolation(ErrorCode.NOT_FOUND);
        }
        return documents.listByOwner(companyId, DocumentOwnerType.DRIVER.name(), driverId, includeArchived).stream()
                .map(ComplianceDocumentDto::from)
                .toList();
    }
}
