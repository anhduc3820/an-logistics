package vn.anlogistics.tms.shared;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class FakeAdapterGuardTest {

    @Test
    void prodRefusesEveryFakeAdapter() {
        assertRefused("tms.geocoding.provider", "fake");
        assertRefused("tms.push.sender", "memory");
        assertRefused("tms.push.sender", "Memory");
        assertRefused("tms.tracking.provider", "simulated");
    }

    @Test
    void stagingMayUseFakesAndProdMayUseNone() {
        var staging = environment("staging", "tms.tracking.provider", "simulated");
        var prod = environment("prod", "tms.geocoding.provider", "none");

        assertThatCode(() -> new FakeAdapterGuard(staging)).doesNotThrowAnyException();
        assertThatCode(() -> new FakeAdapterGuard(prod)).doesNotThrowAnyException();
    }

    private static void assertRefused(String key, String value) {
        var env = environment("prod", key, value);
        assertThatThrownBy(() -> new FakeAdapterGuard(env))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(key);
    }

    private static MockEnvironment environment(String env, String key, String value) {
        return new MockEnvironment().withProperty("tms.env", env).withProperty(key, value);
    }
}
