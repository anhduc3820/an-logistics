package vn.anlogistics.tms.shared;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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

    @Test
    void prodRefusesEveryStorageModeExceptS3() {
        assertRefused("tms.storage.mode", "local");
        assertRefused("tms.storage.mode", "");
        assertRefused("tms.storage.mode", "S4");

        var missing = explicitIntegrations().withProperty("tms.env", "prod");
        assertThatThrownBy(() -> new FakeAdapterGuard(missing))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("tms.storage.mode");
    }

    @Test
    void prodStartsWithS3AndStagingMayStoreLocally() {
        var prod = environment("prod", "tms.storage.mode", "s3");
        var staging = environment("staging", "tms.storage.mode", "local");

        assertThatCode(() -> new FakeAdapterGuard(prod)).doesNotThrowAnyException();
        assertThatCode(() -> new FakeAdapterGuard(staging)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"TMS_PUSH_SENDER", "TMS_MAIL_SENDER", "TMS_TRACKING_PROVIDER", "TMS_GEOCODING_PROVIDER"})
    void prodRefusesAMissingBlankOrUnknownIntegrationState(String variable) {
        assertRefused(variable, "");
        assertRefused(variable, " ");
        assertRefused(variable, "nonee");

        var missing = new MockEnvironment();
        List.of("TMS_PUSH_SENDER", "TMS_MAIL_SENDER", "TMS_TRACKING_PROVIDER", "TMS_GEOCODING_PROVIDER").stream()
                .filter(name -> !name.equals(variable))
                .forEach(name -> missing.setProperty(name, "none"));
        missing.setProperty("tms.env", "prod");
        missing.setProperty("tms.storage.mode", "s3");
        assertThatThrownBy(() -> new FakeAdapterGuard(missing))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(variable);
    }

    @Test
    void prodStartsWithEveryRealIntegration() {
        var prod = environment("prod", "TMS_PUSH_SENDER", "webpush")
                .withProperty("tms.push.vapid.public-key", "public")
                .withProperty("tms.push.vapid.private-key", "private")
                .withProperty("TMS_MAIL_SENDER", "ses")
                .withProperty("tms.mail.from", "no-reply@example.test")
                .withProperty("TMS_GEOCODING_PROVIDER", "vietmap");

        assertThatCode(() -> new FakeAdapterGuard(prod)).doesNotThrowAnyException();
    }

    @Test
    void prodRefusesARealIntegrationWithoutItsSettings() {
        assertThatThrownBy(() -> new FakeAdapterGuard(environment("prod", "TMS_MAIL_SENDER", "ses")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("tms.mail.from");

        var halfKeyPair =
                environment("prod", "TMS_PUSH_SENDER", "webpush").withProperty("tms.push.vapid.private-key", "s3cret");
        assertThatThrownBy(() -> new FakeAdapterGuard(halfKeyPair))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("tms.push.vapid.public-key")
                .hasMessageNotContaining("s3cret");
    }

    @Test
    void stagingStartsWithoutExplicitIntegrationStates() {
        var staging = new MockEnvironment().withProperty("tms.env", "staging");

        assertThatCode(() -> new FakeAdapterGuard(staging)).doesNotThrowAnyException();
    }

    private static void assertRefused(String key, String value) {
        var env = environment("prod", key, value);
        assertThatThrownBy(() -> new FakeAdapterGuard(env))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(key);
    }

    private static MockEnvironment environment(String env, String key, String value) {
        return explicitIntegrations()
                .withProperty("tms.env", env)
                .withProperty("tms.storage.mode", "s3")
                .withProperty(key, value);
    }

    private static MockEnvironment explicitIntegrations() {
        return new MockEnvironment()
                .withProperty("TMS_PUSH_SENDER", "none")
                .withProperty("TMS_MAIL_SENDER", "none")
                .withProperty("TMS_TRACKING_PROVIDER", "none")
                .withProperty("TMS_GEOCODING_PROVIDER", "none");
    }
}
