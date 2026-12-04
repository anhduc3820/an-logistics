package vn.anlogistics.tms.masterdata.application;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.masterdata.infrastructure.LocationStore;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** MDM-06: chi tiết địa điểm ({@code GET /locations/{id}}). */
@Component
public class GetLocationUseCase {

    private final CompanyContext context;
    private final LocationStore store;

    GetLocationUseCase(CompanyContext context, LocationStore store) {
        this.context = context;
        this.store = store;
    }

    @RequiresPermission(Permission.MASTERDATA_READ)
    public ListLocationsUseCase.LocationView handle(UUID id) {
        return store.findById(context.requireCompanyId(), id)
                .map(ListLocationsUseCase.LocationView::from)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND, List.of()));
    }
}
