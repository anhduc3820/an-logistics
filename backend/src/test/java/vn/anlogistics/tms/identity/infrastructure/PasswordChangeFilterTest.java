package vn.anlogistics.tms.identity.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import tools.jackson.databind.json.JsonMapper;
import vn.anlogistics.tms.identity.infrastructure.UserSessionStore.SessionState;

/** TC-501-U1: tài khoản còn mật khẩu do quản trị đặt chỉ đi được vài đường (tab 7, ENG-501). */
class PasswordChangeFilterTest {

    private UserSessionStore sessionStore;
    private SecurityConfig.SessionTrackingFilter filter;

    @BeforeEach
    void setUp() {
        sessionStore = mock(UserSessionStore.class);
        var properties = new SecurityProperties(
                5, 50, Duration.ofMinutes(15), 20, Duration.ofHours(8), Duration.ofDays(30), Duration.ofMinutes(5));
        filter = new SecurityConfig.SessionTrackingFilter(
                sessionStore,
                properties,
                Clock.fixed(Instant.parse("2026-12-24T03:00:00Z"), ZoneOffset.UTC),
                JsonMapper.builder().build());
        login("sess-1");
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private static void login(String sessionId) {
        var principal = new TmsUserPrincipal(UUID.randomUUID(), UUID.randomUUID(), Set.of("DRIVER"), sessionId);
        SecurityContextHolder.getContext()
                .setAuthentication(UsernamePasswordAuthenticationToken.authenticated(principal, null, List.of()));
    }

    private MockHttpServletResponse call(String method, String uri, SessionState state) throws Exception {
        when(sessionStore.stateOf(any(), any())).thenReturn(state);
        var response = new MockHttpServletResponse();
        var chain = new MockFilterChain();
        filter.doFilter(new MockHttpServletRequest(method, uri), response, chain);
        // Bị chặn thì không được đi tiếp
        assertThat(chain.getRequest() != null).isEqualTo(response.getStatus() == 200);
        return response;
    }

    @ParameterizedTest
    @CsvSource({
        "GET, /api/v1/me",
        "POST, /api/v1/me/password",
        "POST, /api/v1/auth/logout",
        "POST, /api/v1/auth/login",
        "POST, /api/v1/driver/events:batch",
        "POST, /api/v1/driver/events%3Abatch",
        "POST, /api/v1/driver/events/undeliverable",
        "POST, /api/v1/driver/uploads",
        "GET, /p/abc",
        "GET, /t/abc",
        "GET, /actuator/health"
    })
    void allowsWhatIsNeededBeforeTheChange(String method, String uri) throws Exception {
        assertThat(call(method, uri, new SessionState(false, true)).getStatus()).isEqualTo(200);
    }

    @ParameterizedTest
    @CsvSource({
        "GET, /api/v1/orders",
        "GET, /api/v1/driver/bootstrap",
        "GET, /api/v1/driver/trips",
        "GET, /api/v1/stream",
        "GET, /api/v1/me/password",
        "POST, /api/v1/me",
        "GET, /api/v1/me/notifications",
        "GET, /api/v1/driver/uploads",
        "POST, /api/v1/driver/uploads/x",
        "POST, /api/v1/driver/client-logs"
    })
    void refusesEverythingElse(String method, String uri) throws Exception {
        var response = call(method, uri, new SessionState(false, true));
        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentAsString()).contains("PASSWORD_CHANGE_REQUIRED");
    }

    @Test
    void doesNotTouchAccountsWithoutTheFlag() throws Exception {
        assertThat(call("GET", "/api/v1/orders", new SessionState(false, false)).getStatus())
                .isEqualTo(200);
    }

    @Test
    void revokedSessionStaysRevoked() throws Exception {
        var response = call("GET", "/api/v1/me", new SessionState(true, true));
        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).contains("SESSION_REVOKED");
    }

    @Test
    void sessionWithoutIdStillFollowsTheFlag() throws Exception {
        login("");
        assertThat(call("GET", "/api/v1/orders", new SessionState(false, true)).getStatus())
                .isEqualTo(403);
    }
}
