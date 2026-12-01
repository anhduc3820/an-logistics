package vn.anlogistics.tms.shared;

import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Người (hoặc việc nền) đang thực hiện use case. Việc nền chạy dưới {@link #system()} với vai trò {@code SYSTEM}
 * (tab 1 § Việc chạy nền); {@code SYSTEM} không phải vai trò Casbin (Đ-25).
 */
public record Actor(@Nullable UUID userId, @Nullable UUID companyId, Set<String> roles) {

    public static final String SYSTEM_ROLE = "SYSTEM";

    public Actor {
        roles = Set.copyOf(roles);
    }

    public static Actor system() {
        return new Actor(null, null, Set.of(SYSTEM_ROLE));
    }

    /** Việc nền: không có người dùng. Người dùng có vai trò mang mã {@code SYSTEM} vẫn chỉ là người dùng. */
    public boolean isSystem() {
        return userId == null && roles.contains(SYSTEM_ROLE);
    }
}
