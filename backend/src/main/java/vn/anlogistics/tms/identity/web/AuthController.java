package vn.anlogistics.tms.identity.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.identity.application.LoginUseCase;
import vn.anlogistics.tms.identity.application.LogoutUseCase;
import vn.anlogistics.tms.identity.domain.ClientType;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** PLT-01: đăng nhập bằng số điện thoại + mật khẩu và đăng xuất phiên cookie (tab 4, ADR-07). */
@RestController
@RequestMapping("/api/v1/auth")
class AuthController {

    private final LoginUseCase loginUseCase;
    private final LogoutUseCase logoutUseCase;
    private final HttpSessionSecurityContextRepository securityContextRepository =
            new HttpSessionSecurityContextRepository();

    AuthController(LoginUseCase loginUseCase, LogoutUseCase logoutUseCase) {
        this.loginUseCase = loginUseCase;
        this.logoutUseCase = logoutUseCase;
    }

    record LoginRequest(
            @NotBlank @Size(max = 30) String phone,
            @NotBlank @Size(max = 200) String password,
            @Nullable ClientType client,
            @Nullable UUID deviceId,
            @Nullable @Size(max = 120) String deviceName) {}

    record LoginResponse(
            UUID id,
            UUID companyId,
            String fullName,
            String phone,
            boolean mustChangePassword,
            Set<String> roles,
            Set<String> permissions) {}

    @PostMapping("/login")
    @UseCaseEndpoint(LoginUseCase.class)
    LoginResponse login(
            @Valid @RequestBody LoginRequest body, HttpServletRequest request, HttpServletResponse response) {
        var session = request.getSession(true);
        if (!session.isNew()) {
            request.changeSessionId();
        }
        var sessionPrimaryId = session.getId();
        var clientIp = request.getRemoteAddr() == null ? "0.0.0.0" : request.getRemoteAddr();
        var userAgent = request.getHeader("User-Agent");

        var result = loginUseCase.handle(new LoginUseCase.Command(
                body.phone(),
                body.password(),
                body.client() == null ? ClientType.WEB : body.client(),
                body.deviceId(),
                body.deviceName(),
                clientIp,
                userAgent,
                sessionPrimaryId));

        session.setMaxInactiveInterval((int) result.sessionTimeout().toSeconds());
        var auth = UsernamePasswordAuthenticationToken.authenticated(result.principal(), null, List.of());
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(auth);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);

        return new LoginResponse(
                result.userId(),
                result.companyId(),
                result.fullName(),
                result.phone(),
                result.mustChangePassword(),
                result.roles(),
                result.permissions());
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @UseCaseEndpoint(LogoutUseCase.class)
    void logout(HttpServletRequest request) {
        var session = request.getSession(false);
        var sessionId = session != null ? session.getId() : "";
        logoutUseCase.handle(sessionId);
        if (session != null) {
            session.invalidate();
        }
        SecurityContextHolder.clearContext();
    }
}
