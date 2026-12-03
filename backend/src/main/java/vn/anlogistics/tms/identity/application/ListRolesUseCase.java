package vn.anlogistics.tms.identity.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.identity.infrastructure.RoleDirectory;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** PLT-02: danh sách vai trò của công ty ({@code GET /roles}). */
@Component
public class ListRolesUseCase {

    public record RoleView(
            UUID id,
            String code,
            String name,
            boolean isSystem,
            @Nullable Instant archivedAt,
            long version) {}

    private final CompanyContext context;
    private final RoleDirectory directory;

    ListRolesUseCase(CompanyContext context, RoleDirectory directory) {
        this.context = context;
        this.directory = directory;
    }

    @RequiresPermission(Permission.USER_MANAGE)
    public List<RoleView> handle() {
        return directory.listRoles(context.requireCompanyId()).stream()
                .map(r -> new RoleView(r.id(), r.code(), r.name(), r.isSystem(), r.archivedAt(), r.version()))
                .toList();
    }
}
