package vn.anlogistics.tms.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PushEndpointTest {

    @Test
    void acceptsPushServiceUrl() {
        assertThat(PushEndpoint.isAcceptable("https://fcm.googleapis.com/fcm/send/abc:def"))
                .isTrue();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "http://fcm.googleapis.com/x",
                "https://localhost/x",
                "https://app.localhost/x",
                "https://127.0.0.1/x",
                "https://10.0.0.5/x",
                "https://[::1]/x",
                "https://169.254.169.254/latest/meta-data",
                "https://redis/x",
                "https://localhost./x",
                "https://db.internal./x",
                "https:///x",
                "not a url"
            })
    void rejectsAddressesTheServerMustNotCall(String endpoint) {
        assertThat(PushEndpoint.isAcceptable(endpoint)).isFalse();
    }
}
