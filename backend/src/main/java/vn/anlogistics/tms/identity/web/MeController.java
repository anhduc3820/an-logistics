package vn.anlogistics.tms.identity.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.identity.application.ChangeOwnPasswordUseCase;
import vn.anlogistics.tms.identity.application.GetCurrentUserUseCase;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** PLT-01 / PLT-02: hồ sơ người dùng hiện tại ({@code GET /me}) và tự đổi mật khẩu ({@code POST /me/password}). */
@RestController
@RequestMapping("/api/v1/me")
class MeController {

    private final GetCurrentUserUseCase getCurrentUser;
    private final ChangeOwnPasswordUseCase changeOwnPassword;

    MeController(GetCurrentUserUseCase getCurrentUser, ChangeOwnPasswordUseCase changeOwnPassword) {
        this.getCurrentUser = getCurrentUser;
        this.changeOwnPassword = changeOwnPassword;
    }

    record ChangePasswordRequest(
            @NotBlank @Size(max = 200) String currentPassword,
            @NotBlank @Size(max = 200) String newPassword) {}

    @GetMapping
    @UseCaseEndpoint(GetCurrentUserUseCase.class)
    GetCurrentUserUseCase.CurrentUser me() {
        return getCurrentUser.handle();
    }

    @PostMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @UseCaseEndpoint(ChangeOwnPasswordUseCase.class)
    void changePassword(
            @Valid @RequestBody ChangePasswordRequest body,
            // Không dùng HttpSession.getId(): một lần đăng nhập sai đổi mã đó, còn user_sessions giữ mã cũ (EP-008-R09)
            @AuthenticationPrincipal(expression = "sessionPrimaryId()") String sessionPrimaryId) {
        changeOwnPassword.handle(
                new ChangeOwnPasswordUseCase.Command(body.currentPassword(), body.newPassword(), sessionPrimaryId));
    }
}
