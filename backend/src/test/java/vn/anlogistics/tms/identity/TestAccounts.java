package vn.anlogistics.tms.identity;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import vn.anlogistics.tms.identity.infrastructure.PolicyReloader;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.ActorPrincipal;

/**
 * Chỉ trong kiểm thử: tạo người dùng có vai trò (chèn thẳng dòng {@code g} rồi nạp lại chính sách) và giả đăng nhập,
 * cho tới khi có đăng nhập thật ở P04.
 */
public final class TestAccounts {

    private record Principal(Actor actor) implements ActorPrincipal {}

    private TestAccounts() {}

    public record CreatedAccount(UUID userId, String phone, String rawPassword) {}

    public static UUID create(JdbcClient jdbc, PolicyReloader reloader, UUID companyId, String... roleCodes) {
        return createWithPassword(jdbc, reloader, companyId, "not-a-password", roleCodes)
                .userId();
    }

    public static CreatedAccount createWithPassword(
            JdbcClient jdbc, PolicyReloader reloader, UUID companyId, String passwordHash, String... roleCodes) {
        var userId = UUID.randomUUID();
        var phone = "+8490" + ThreadLocalRandom.current().nextLong(1_000_000L, 9_999_999L);
        jdbc.sql("""
                        insert into identity.users (id, company_id, phone, full_name, password_hash, must_change_password)
                        values (:id, :company, :phone, 'Người dùng kiểm thử', :hash, false)""")
                .param("id", userId)
                .param("company", companyId)
                .param("phone", phone)
                .param("hash", passwordHash)
                .update();
        for (var role : roleCodes) {
            jdbc.sql("insert into identity.casbin_rule (ptype, v0, v1, v2) values ('g', :user, :role, :company)")
                    .param("user", userId.toString())
                    .param("role", role)
                    .param("company", companyId.toString())
                    .update();
        }
        jdbc.sql("update identity.authz_policy_version set version = version + 1, updated_at = :at where id = 1")
                .param("at", Timestamp.from(Instant.parse("2026-12-01T00:00:00Z")))
                .update();
        reloader.reload();
        return new CreatedAccount(userId, phone, passwordHash);
    }

    /** Giả luồng việc nền đã đặt {@link Actor#system()}. */
    public static void loginAsSystem() {
        SecurityContextHolder.getContext()
                .setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                        new Principal(Actor.system()), null, java.util.List.of()));
    }

    public static void login(UUID userId, UUID companyId, String... roleCodes) {
        Set<String> roles = Arrays.stream(roleCodes).collect(Collectors.toSet());
        SecurityContextHolder.getContext()
                .setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                        new Principal(new Actor(userId, companyId, roles)), null, java.util.List.of()));
    }
}
