package vn.anlogistics.tms.fleet.application;

import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.fleet.infrastructure.DriverStore;
import vn.anlogistics.tms.identity.IdentityApi;
import vn.anlogistics.tms.shared.AccessScope;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

@Component
public class ListDriversUseCase {

    public record DriverPageView(List<DriverDto> items, long total, int page, int size) {}

    private final CompanyContext context;
    private final IdentityApi identity;
    private final DriverStore store;

    ListDriversUseCase(CompanyContext context, IdentityApi identity, DriverStore store) {
        this.context = context;
        this.identity = identity;
        this.store = store;
    }

    @Transactional(readOnly = true)
    @RequiresPermission(Permission.FLEET_READ)
    public DriverPageView handle(
            @Nullable String status, @Nullable UUID branchId, boolean includeArchived, int page, int size) {
        var companyId = context.requireCompanyId();
        var actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var scope = AccessScope.company(companyId).withBranches(identity.branchIdsOf(companyId, actorId));
        var safePage = Math.max(0, page);
        var safeSize = Math.clamp(size, 1, 200);
        var result = store.list(scope, status, branchId, includeArchived, safePage, safeSize);
        var items = result.items().stream()
                .map(row -> DriverDto.from(
                        row, identity.findUserProfile(companyId, row.userId()).orElse(null)))
                .toList();
        return new DriverPageView(items, result.total(), safePage, safeSize);
    }
}
