package vn.anlogistics.tms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Bảng mong đợi của kiểm thử quyền endpoint: endpoint mới không khai {@code x-permission} phải làm build lỗi. */
class EndpointExpectationTest {

    static final Map<String, List<String>> MATRIX = Map.of(
            "audit.read", List.of("ADMIN"),
            "audit.read.settlement", List.of("ACCOUNTANT"),
            "trip.dispatch", List.of("ADMIN", "DISPATCHER"));

    static final Map<String, Object> EITHER = Map.of("anyOf", List.of("audit.read", "audit.read.settlement"));

    @Test
    void anyOfAllowsRolesWithEitherPermission() {
        assertThat(EndpointExpectation.of(EITHER, "ADMIN", MATRIX, false))
                .contains(200)
                .doesNotContain(403, 404);
        assertThat(EndpointExpectation.of(EITHER, "ACCOUNTANT", MATRIX, false)).contains(200);
        assertThat(EndpointExpectation.of(EITHER, "DRIVER", MATRIX, false)).containsExactly(403);
        assertThat(EndpointExpectation.of(EITHER, null, MATRIX, false)).containsExactly(401);
    }

    @Test
    void allOfRequiresEveryPermissionAndPathParameterMayBeMissing() {
        Map<String, Object> both = Map.of("allOf", List.of("audit.read", "trip.dispatch"));
        assertThat(EndpointExpectation.of(both, "ADMIN", MATRIX, true)).contains(200, 404);
        assertThat(EndpointExpectation.of(both, "DISPATCHER", MATRIX, true)).containsExactly(403);
    }

    @Test
    void publicAndAuthenticated() {
        assertThat(EndpointExpectation.of("public", null, MATRIX, false)).contains(200, 429);
        assertThat(EndpointExpectation.of("authenticated", null, MATRIX, false)).containsExactly(401);
        assertThat(EndpointExpectation.of("authenticated", "DRIVER", MATRIX, false))
                .contains(200);
    }

    @Test
    void missingXPermissionFails() {
        assertThatThrownBy(() -> EndpointExpectation.of(null, "ADMIN", MATRIX, false))
                .isInstanceOf(AssertionError.class);
    }

    /** Khoá có mặt mà không có mã quyền nào thì không được coi là "ai đăng nhập cũng được". */
    @Test
    void keyWithoutPermissionCodesFails() {
        for (var key : List.of("allOf", "anyOf")) {
            for (var value : new Object[] {null, List.of(), "audit.read"}) {
                var permission = Collections.singletonMap(key, value);
                assertThatThrownBy(() -> EndpointExpectation.of(permission, "DRIVER", MATRIX, false))
                        .as("%s", permission)
                        .isInstanceOf(AssertionError.class);
            }
        }
    }

    @Test
    void emptyOrUnknownPermissionFails() {
        assertThatThrownBy(() -> EndpointExpectation.of(Map.of(), "ADMIN", MATRIX, false))
                .isInstanceOf(AssertionError.class);
        assertThatThrownBy(() -> EndpointExpectation.of(Map.of("anyOf", List.of("no.such")), "ADMIN", MATRIX, false))
                .isInstanceOf(AssertionError.class);
    }
}
