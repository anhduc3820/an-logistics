package vn.anlogistics.tms.identity.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.identity.application.ArchiveRoleUseCase;
import vn.anlogistics.tms.identity.application.ChangeRolePermissionsUseCase;
import vn.anlogistics.tms.identity.application.GetRolePermissionsUseCase;
import vn.anlogistics.tms.identity.application.ListRolesUseCase;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** PLT-02: vai trò và tập quyền (tab 4 § Nền tảng). */
@RestController
@RequestMapping("/api/v1/roles")
class RoleController {

    private final ListRolesUseCase listRoles;
    private final GetRolePermissionsUseCase getRolePermissions;
    private final ChangeRolePermissionsUseCase changeRolePermissions;
    private final ArchiveRoleUseCase archiveRole;

    RoleController(
            ListRolesUseCase listRoles,
            GetRolePermissionsUseCase getRolePermissions,
            ChangeRolePermissionsUseCase changeRolePermissions,
            ArchiveRoleUseCase archiveRole) {
        this.listRoles = listRoles;
        this.getRolePermissions = getRolePermissions;
        this.changeRolePermissions = changeRolePermissions;
        this.archiveRole = archiveRole;
    }

    record UpdatePermissionsRequest(
            @NotNull @Size(max = 64) Set<String> permissions,
            @NotNull Long version) {}

    record ArchiveRoleRequest(@NotNull Long version) {}

    @GetMapping
    @UseCaseEndpoint(ListRolesUseCase.class)
    List<ListRolesUseCase.RoleView> list() {
        return listRoles.handle();
    }

    @GetMapping("/{id}/permissions")
    @UseCaseEndpoint(GetRolePermissionsUseCase.class)
    GetRolePermissionsUseCase.RolePermissionsView permissions(@PathVariable UUID id) {
        return getRolePermissions.handle(id);
    }

    @PutMapping("/{id}/permissions")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @UseCaseEndpoint(ChangeRolePermissionsUseCase.class)
    void updatePermissions(@PathVariable UUID id, @Valid @RequestBody UpdatePermissionsRequest body) {
        changeRolePermissions.handle(new ChangeRolePermissionsUseCase.Command(id, body.permissions(), body.version()));
    }

    @PostMapping("/{id}/archive")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @UseCaseEndpoint(ArchiveRoleUseCase.class)
    void archive(@PathVariable UUID id, @Valid @RequestBody ArchiveRoleRequest body) {
        archiveRole.handle(id, body.version());
    }
}
