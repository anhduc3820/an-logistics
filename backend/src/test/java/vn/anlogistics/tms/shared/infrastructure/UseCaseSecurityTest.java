package vn.anlogistics.tms.shared.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.ActorPrincipal;
import vn.anlogistics.tms.shared.security.AuthenticatedOnly;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.PermissionChecker;
import vn.anlogistics.tms.shared.security.PublicEndpoint;
import vn.anlogistics.tms.shared.security.RequiresPermission;
import vn.anlogistics.tms.shared.security.SystemOnly;

/**
 * Mỗi đánh dấu của use case có ca được và ca bị chặn (ADR-23, tab 7 § Quyền): chưa đăng nhập là lỗi xác thực (401),
 * thiếu quyền là từ chối (403). Chạy không cần cơ sở dữ liệu: bộ kiểm quyền giả.
 */
class UseCaseSecurityTest {

    static class Probes {
        @RequiresPermission(Permission.TRIP_DISPATCH)
        public String dispatch() {
            return "ok";
        }

        @RequiresPermission(anyOf = {Permission.MAP_VIEW, Permission.TRIP_READ})
        public String stream() {
            return "ok";
        }

        @RequiresPermission({Permission.TRIP_READ, Permission.TRIP_DISPATCH})
        public String both() {
            return "ok";
        }

        @AuthenticatedOnly
        public String me() {
            return "ok";
        }

        @PublicEndpoint
        public String login() {
            return "ok";
        }

        @SystemOnly
        public String job() {
            return "ok";
        }

        Actor seenByScheduled;

        @Scheduled(fixedDelayString = "PT1H")
        @SystemOnly
        public void tick() {
            var authentication = SecurityContextHolder.getContext().getAuthentication();
            seenByScheduled = ((ActorPrincipal) authentication.getPrincipal()).actor();
        }

        // proxy CGLIB không chép trường: đọc qua phương thức (bài học P01)
        public Actor seenByScheduled() {
            return seenByScheduled;
        }
    }

    static class Listener {
        private final CompletableFuture<Actor> seen = new CompletableFuture<>();

        @ApplicationModuleListener
        @SystemOnly
        public void on(String event) {
            var authentication = SecurityContextHolder.getContext().getAuthentication();
            seen.complete(((ActorPrincipal) authentication.getPrincipal()).actor());
        }

        public CompletableFuture<Actor> seen() {
            return seen;
        }
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAsync
    static class Beans {
        static final Set<Permission> GRANTED = new HashSet<>();

        @Bean
        Probes probes() {
            return new Probes();
        }

        @Bean
        Listener listener() {
            return new Listener();
        }

        @Bean
        PermissionChecker checker() {
            return (actor, permission) -> GRANTED.contains(permission);
        }
    }

    record Principal(Actor actor) implements ActorPrincipal {}

    static AnnotationConfigApplicationContext context;
    static Probes probes;

    @BeforeAll
    static void start() {
        context = new AnnotationConfigApplicationContext(MethodSecurityConfig.class, Beans.class);
        probes = context.getBean(Probes.class);
    }

    @AfterAll
    static void stop() {
        context.close();
    }

    @AfterEach
    void reset() {
        SecurityContextHolder.clearContext();
        Beans.GRANTED.clear();
    }

    private static void login(Actor actor) {
        SecurityContextHolder.getContext()
                .setAuthentication(
                        UsernamePasswordAuthenticationToken.authenticated(new Principal(actor), null, List.of()));
    }

    private static void user(Permission... permissions) {
        login(new Actor(UUID.randomUUID(), UUID.randomUUID(), Set.of("TEST")));
        Beans.GRANTED.addAll(List.of(permissions));
    }

    private static void anonymous() {
        SecurityContextHolder.getContext()
                .setAuthentication(new AnonymousAuthenticationToken(
                        "key", "anonymousUser", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
    }

    @Test
    void requiresPermission_allowsUserWithPermission() {
        user(Permission.TRIP_DISPATCH);
        assertThat(probes.dispatch()).isEqualTo("ok");
    }

    @Test
    void requiresPermission_deniesUserWithout() {
        user(Permission.TRIP_READ);
        assertThatThrownBy(probes::dispatch).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void requiresPermission_deniesSystemActor() {
        login(Actor.system());
        Beans.GRANTED.add(Permission.TRIP_DISPATCH);
        assertThatThrownBy(probes::dispatch).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void requiresPermission_anonymousIsUnauthenticated() {
        anonymous();
        assertThatThrownBy(probes::dispatch).isInstanceOf(AuthenticationException.class);
    }

    @Test
    void requiresPermission_noAuthenticationIsUnauthenticated() {
        assertThatThrownBy(probes::dispatch).isInstanceOf(AuthenticationException.class);
    }

    @Test
    void anyOf_allowsEither() {
        user(Permission.TRIP_READ);
        assertThat(probes.stream()).isEqualTo("ok");
    }

    @Test
    void anyOf_deniesNeither() {
        user(Permission.TRIP_DISPATCH);
        assertThatThrownBy(probes::stream).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void value_requiresEveryListedPermission() {
        user(Permission.TRIP_READ);
        assertThatThrownBy(probes::both).isInstanceOf(AccessDeniedException.class);
        Beans.GRANTED.add(Permission.TRIP_DISPATCH);
        assertThat(probes.both()).isEqualTo("ok");
    }

    @Test
    void authenticatedOnly_allowsUser() {
        user();
        assertThat(probes.me()).isEqualTo("ok");
    }

    @Test
    void authenticatedOnly_anonymousIsUnauthenticated() {
        anonymous();
        assertThatThrownBy(probes::me).isInstanceOf(AuthenticationException.class);
    }

    @Test
    void authenticatedOnly_deniesSystemActor() {
        login(Actor.system());
        assertThatThrownBy(probes::me).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void publicEndpoint_allowsAnonymous() {
        anonymous();
        assertThat(probes.login()).isEqualTo("ok");
    }

    @Test
    void publicEndpoint_deniesSystemActor() {
        login(Actor.system());
        assertThatThrownBy(probes::login).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void systemOnly_allowsSystemActor() {
        login(Actor.system());
        assertThat(probes.job()).isEqualTo("ok");
    }

    @Test
    void systemOnly_deniesUser() {
        user(Permission.values());
        assertThatThrownBy(probes::job).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void publicEndpoint_allowsNoAuthentication() {
        assertThat(probes.login()).isEqualTo("ok");
    }

    @Test
    void systemOnly_deniesUserWhoseRoleIsNamedSystem() {
        login(new Actor(UUID.randomUUID(), UUID.randomUUID(), Set.of(Actor.SYSTEM_ROLE)));
        assertThatThrownBy(probes::job).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void moduleListenerRunsAsSystemOnItsAsyncThread() throws Exception {
        context.getBean(Listener.class).on("event");
        var seen = context.getBean(Listener.class).seen().get(5, TimeUnit.SECONDS);
        assertThat(seen.isSystem()).isTrue();
    }

    @Test
    void scheduledMethodRunsAsSystemWhenNoOneIsLoggedIn() {
        probes.tick();
        assertThat(probes.seenByScheduled().isSystem()).isTrue();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void scheduledMethodCalledByUserIsDenied() {
        user(Permission.values());
        assertThatThrownBy(probes::tick).isInstanceOf(AccessDeniedException.class);
    }
}
