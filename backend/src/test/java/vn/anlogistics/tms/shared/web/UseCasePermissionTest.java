package vn.anlogistics.tms.shared.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.shared.security.AuthenticatedOnly;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.PublicEndpoint;
import vn.anlogistics.tms.shared.security.RequiresPermission;
import vn.anlogistics.tms.shared.security.SystemOnly;

/** Định dạng {@code x-permission} lấy từ đánh dấu của use case (tab 4 § Quy ước API, Đ-32). */
class UseCasePermissionTest {

    static class Open {
        @PublicEndpoint
        public void handle() {}
    }

    static class LoggedIn {
        @AuthenticatedOnly
        public void handle() {}
    }

    static class One {
        @RequiresPermission(Permission.TRIP_DISPATCH)
        public void handle() {}
    }

    static class Either {
        @RequiresPermission(anyOf = {Permission.AUDIT_READ, Permission.AUDIT_READ_SETTLEMENT})
        public void handle() {}
    }

    static class Job {
        @SystemOnly
        public void handle() {}
    }

    static class Unmarked {
        public void handle() {}
    }

    @Test
    void publicAndAuthenticatedAreWords() {
        assertThat(UseCasePermission.describe(Open.class)).isEqualTo("public");
        assertThat(UseCasePermission.describe(LoggedIn.class)).isEqualTo("authenticated");
    }

    @Test
    void permissionsListOnlyNonEmptyKeys() {
        assertThat(UseCasePermission.describe(One.class)).isEqualTo(Map.of("allOf", List.of("trip.dispatch")));
        assertThat(UseCasePermission.describe(Either.class))
                .isEqualTo(Map.of("anyOf", List.of("audit.read", "audit.read.settlement")));
    }

    @Test
    void systemOnlyUseCaseCannotBeAnEndpoint() {
        assertThatThrownBy(() -> UseCasePermission.describe(Job.class))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("@SystemOnly");
    }

    @Test
    void useCaseWithoutMarkerFailsSpecGeneration() {
        assertThatThrownBy(() -> UseCasePermission.describe(Unmarked.class))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("exactly one");
    }
}
