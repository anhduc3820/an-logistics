package vn.anlogistics.tms.fleet.application;

import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.fleet.infrastructure.VehicleStore;
import vn.anlogistics.tms.identity.IdentityApi;
import vn.anlogistics.tms.shared.AccessScope;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

@Component
public class ListVehiclesUseCase {

    public record VehiclePageView(List<VehicleDto> items, long total, int page, int size) {}

    private final CompanyContext context;
    private final IdentityApi identity;
    private final VehicleStore store;

    ListVehiclesUseCase(CompanyContext context, IdentityApi identity, VehicleStore store) {
        this.context = context;
        this.identity = identity;
        this.store = store;
    }

    @Transactional(readOnly = true)
    @RequiresPermission(Permission.FLEET_READ)
    public VehiclePageView handle(
            @Nullable String q,
            @Nullable String kind,
            @Nullable String availability,
            @Nullable UUID branchId,
            boolean includeArchived,
            int page,
            int size) {
        var companyId = context.requireCompanyId();
        var actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var scope = AccessScope.company(companyId).withBranches(identity.branchIdsOf(companyId, actorId));
        var safePage = Math.max(0, page);
        var safeSize = Math.clamp(size, 1, 200);
        var result = store.list(scope, q, kind, availability, branchId, includeArchived, safePage, safeSize);
        return new VehiclePageView(
                result.items().stream().map(VehicleDto::from).toList(), result.total(), safePage, safeSize);
    }
}
