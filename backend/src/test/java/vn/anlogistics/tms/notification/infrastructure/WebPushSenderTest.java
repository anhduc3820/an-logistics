package vn.anlogistics.tms.notification.infrastructure;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matching;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.status;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import vn.anlogistics.tms.identity.IdentityApi;
import vn.anlogistics.tms.notification.application.PushSender.Delivery;
import vn.anlogistics.tms.notification.application.PushSender.PushMessage;
import vn.anlogistics.tms.notification.application.PushSender.PushResult;

class WebPushSenderTest {

    @RegisterExtension
    static final WireMockExtension PUSH = WireMockExtension.newInstance().build();

    private static final Base64.Encoder URL = Base64.getUrlEncoder().withoutPadding();

    private final KeyPair vapid = ecKeys();
    private final WebPushSender sender = new WebPushSender(
            HttpClient.newHttpClient(),
            point(vapid),
            Base64.getEncoder().encodeToString(vapid.getPrivate().getEncoded()),
            "mailto:ops@example.com");

    @Test
    void sendsEncryptedUrgentMessageWithTtl() {
        PUSH.stubFor(post("/sub").willReturn(status(201)));

        assertThat(send(true, Duration.ofMinutes(5))).isEqualTo(PushResult.SENT);

        PUSH.verify(postRequestedFor(urlEqualTo("/sub"))
                .withHeader("Content-Encoding", equalTo("aes128gcm"))
                .withHeader("TTL", equalTo("300"))
                .withHeader("Urgency", equalTo("high"))
                .withHeader("Authorization", matching("vapid .+")));
        var body = PUSH.findAll(postRequestedFor(urlEqualTo("/sub"))).getFirst().getBody();
        assertThat(new String(body, StandardCharsets.UTF_8)).doesNotContain("TRIP_DISPATCHED");
    }

    @Test
    void goneSubscriptionsAreReportedForRemoval() {
        for (int code : new int[] {404, 410}) {
            PUSH.stubFor(post("/sub").willReturn(status(code)));
            assertThat(send(false, Duration.ofHours(1))).isEqualTo(PushResult.GONE);
        }
        for (int code : new int[] {429, 500}) {
            PUSH.stubFor(post("/sub").willReturn(status(code)));
            assertThat(send(false, Duration.ofHours(1))).isEqualTo(PushResult.FAILED);
        }
        PUSH.stubFor(post("/sub").willReturn(status(201).withFixedDelay(6000)));
        assertThat(send(false, Duration.ofHours(1))).isEqualTo(PushResult.FAILED);
    }

    private PushResult send(boolean urgent, Duration ttl) {
        var subscription = new IdentityApi.PushSubscription(
                UUID.randomUUID(), PUSH.baseUrl() + "/sub", point(ecKeys()), URL.encodeToString(new byte[16]));
        return sender.send(
                subscription,
                new PushMessage("TRIP_DISPATCHED", UUID.randomUUID(), "Bạn có chuyến mới"),
                new Delivery(urgent, ttl));
    }

    private static KeyPair ecKeys() {
        try {
            var generator = KeyPairGenerator.getInstance("EC");
            generator.initialize(new ECGenParameterSpec("secp256r1"));
            return generator.generateKeyPair();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Điểm không nén 0x04‖X‖Y, dạng trình duyệt dùng. */
    private static String point(KeyPair keys) {
        var w = ((ECPublicKey) keys.getPublic()).getW();
        var out = new byte[65];
        out[0] = 4;
        copy(w.getAffineX().toByteArray(), out, 1);
        copy(w.getAffineY().toByteArray(), out, 33);
        return URL.encodeToString(out);
    }

    private static void copy(byte[] number, byte[] out, int at) {
        var trimmed = number.length > 32 ? Arrays.copyOfRange(number, number.length - 32, number.length) : number;
        System.arraycopy(trimmed, 0, out, at + 32 - trimmed.length, trimmed.length);
    }
}
