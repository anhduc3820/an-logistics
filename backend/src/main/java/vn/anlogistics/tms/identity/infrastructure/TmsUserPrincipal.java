package vn.anlogistics.tms.identity.infrastructure;

import java.io.Serial;
import java.io.Serializable;
import java.security.Principal;
import java.util.Set;
import java.util.UUID;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.ActorPrincipal;

/** Principal lưu trong Spring Session JDBC (ADR-07); chỉ giữ ID, công ty, vai trò (không lưu dữ liệu cá nhân). */
public record TmsUserPrincipal(UUID userId, UUID companyId, Set<String> roles, String sessionPrimaryId)
        implements ActorPrincipal, Principal, Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    public TmsUserPrincipal {
        roles = Set.copyOf(roles);
    }

    @Override
    public Actor actor() {
        return new Actor(userId, companyId, roles);
    }

    /** Tên chủ thể lưu vào {@code shared.spring_session.principal_name} (VARCHAR(100)): UUID 36 ký tự. */
    @Override
    public String getName() {
        return userId.toString();
    }
}
