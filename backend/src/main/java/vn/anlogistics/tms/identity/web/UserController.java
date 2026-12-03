package vn.anlogistics.tms.identity.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.identity.application.CreateUserUseCase;
import vn.anlogistics.tms.identity.application.GetUserUseCase;
import vn.anlogistics.tms.identity.application.ListUserSessionsUseCase;
import vn.anlogistics.tms.identity.application.ListUsersUseCase;
import vn.anlogistics.tms.identity.application.ResetUserPasswordUseCase;
import vn.anlogistics.tms.identity.application.RevokeSingleSessionUseCase;
import vn.anlogistics.tms.identity.application.RevokeUserSessionsUseCase;
import vn.anlogistics.tms.identity.application.UpdateUserUseCase;
import vn.anlogistics.tms.shared.PageResult;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** PLT-01: quản lý tài khoản và phiên theo thiết bị (tab 4 § Nền tảng). */
@RestController
@RequestMapping("/api/v1/users")
class UserController {

    private final ListUsersUseCase listUsers;
    private final GetUserUseCase getUser;
    private final CreateUserUseCase createUser;
    private final UpdateUserUseCase updateUser;
    private final ResetUserPasswordUseCase resetPassword;
    private final ListUserSessionsUseCase listSessions;
    private final RevokeUserSessionsUseCase revokeSessions;
    private final RevokeSingleSessionUseCase revokeSingleSession;

    UserController(
            ListUsersUseCase listUsers,
            GetUserUseCase getUser,
            CreateUserUseCase createUser,
            UpdateUserUseCase updateUser,
            ResetUserPasswordUseCase resetPassword,
            ListUserSessionsUseCase listSessions,
            RevokeUserSessionsUseCase revokeSessions,
            RevokeSingleSessionUseCase revokeSingleSession) {
        this.listUsers = listUsers;
        this.getUser = getUser;
        this.createUser = createUser;
        this.updateUser = updateUser;
        this.resetPassword = resetPassword;
        this.listSessions = listSessions;
        this.revokeSessions = revokeSessions;
        this.revokeSingleSession = revokeSingleSession;
    }

    record CreateUserRequest(
            @NotBlank @Size(max = 30) String phone,
            @NotBlank @Size(max = 120) String fullName,
            @NotBlank @Size(max = 200) String password,
            @Nullable @Size(max = 20) Set<String> roleCodes,
            @Nullable @Size(max = 50) Set<UUID> branchIds) {}

    record UpdateUserRequest(
            @NotBlank @Size(max = 30) String phone,
            @NotBlank @Size(max = 120) String fullName,
            @NotBlank @Size(max = 20) String status,
            @Nullable @Size(max = 20) Set<String> roleCodes,
            @Nullable @Size(max = 50) Set<UUID> branchIds,
            @NotNull Long version) {}

    record ResetPasswordRequest(@NotBlank @Size(max = 200) String newPassword) {}

    @GetMapping
    @UseCaseEndpoint(ListUsersUseCase.class)
    PageResult<ListUsersUseCase.UserView> list(
            @RequestParam(required = false) @Nullable String search,
            @RequestParam(required = false) @Nullable String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return listUsers.handle(search, status, page, size);
    }

    @GetMapping("/{id}")
    @UseCaseEndpoint(GetUserUseCase.class)
    ListUsersUseCase.UserView get(@PathVariable UUID id) {
        return getUser.handle(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @UseCaseEndpoint(CreateUserUseCase.class)
    ListUsersUseCase.UserView create(@Valid @RequestBody CreateUserRequest body) {
        return createUser.handle(new CreateUserUseCase.Command(
                body.phone(),
                body.fullName(),
                body.password(),
                body.roleCodes() == null ? Set.of() : body.roleCodes(),
                body.branchIds() == null ? Set.of() : body.branchIds()));
    }

    @PutMapping("/{id}")
    @UseCaseEndpoint(UpdateUserUseCase.class)
    ListUsersUseCase.UserView update(@PathVariable UUID id, @Valid @RequestBody UpdateUserRequest body) {
        return updateUser.handle(new UpdateUserUseCase.Command(
                id, body.phone(), body.fullName(), body.status(), body.roleCodes(), body.branchIds(), body.version()));
    }

    @PostMapping("/{id}/reset-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @UseCaseEndpoint(ResetUserPasswordUseCase.class)
    void resetPassword(@PathVariable UUID id, @Valid @RequestBody ResetPasswordRequest body) {
        resetPassword.handle(new ResetUserPasswordUseCase.Command(id, body.newPassword()));
    }

    @GetMapping("/{id}/sessions")
    @UseCaseEndpoint(ListUserSessionsUseCase.class)
    List<ListUserSessionsUseCase.SessionView> listSessions(@PathVariable UUID id) {
        return listSessions.handle(id);
    }

    @PostMapping("/{id}/revoke-sessions")
    @UseCaseEndpoint(RevokeUserSessionsUseCase.class)
    Map<String, Integer> revokeSessions(@PathVariable UUID id) {
        return Map.of("revokedCount", revokeSessions.handle(id));
    }

    @PostMapping("/{id}/sessions/{sessionId}/revoke")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @UseCaseEndpoint(RevokeSingleSessionUseCase.class)
    void revokeSingleSession(@PathVariable UUID id, @PathVariable String sessionId) {
        revokeSingleSession.handle(id, sessionId);
    }
}
