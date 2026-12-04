package vn.anlogistics.tms.fleet.application;

import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.fleet.infrastructure.ComplianceDocumentTypeStore;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

@Component
public class ListComplianceDocumentTypesUseCase {

    private final CompanyContext context;
    private final ComplianceDocumentTypeStore store;

    ListComplianceDocumentTypesUseCase(CompanyContext context, ComplianceDocumentTypeStore store) {
        this.context = context;
        this.store = store;
    }

    @Transactional(readOnly = true)
    @RequiresPermission(Permission.FLEET_READ)
    public List<ComplianceDocumentTypeDto> handle(@Nullable String ownerType, boolean includeArchived) {
        var companyId = context.requireCompanyId();
        return store.listAll(companyId).stream()
                .filter(row -> includeArchived || row.archivedAt() == null)
                .filter(row -> ownerType == null
                        || ownerType.isBlank()
                        || row.ownerType().equalsIgnoreCase(ownerType.trim()))
                .map(ComplianceDocumentTypeDto::from)
                .toList();
    }
}
