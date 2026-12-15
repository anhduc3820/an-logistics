package vn.anlogistics.tms.notification.infrastructure;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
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
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import vn.anlogistics.tms.identity.IdentityApi;
import vn.anlogistics.tms.notification.application.PushSender.Delivery;
import vn.anlogistics.tms.notification.application.PushSender.PushMessage;
import vn.anlogistics.tms.notification.application.PushSender.PushResult;

/** PLT-03, P23-T03: APNs giả bằng WireMock (không có khoá {@code .p8} thật ở máy phát triển). */
class ApnsPushSenderTest {

    @RegisterExtension
    static final WireMockExtension APNS = WireMockExtension.newInstance().build();

    private static final String TOKEN = "ab".repeat(32);
    private static final Instant NOW = Instant.parse("2026-12-15T03:00:00Z");

    private final KeyPair keys = ecKeys();
    private final ApnsPushSender sender = new ApnsPushSender(
            HttpClient.newHttpClient(),
            Clock.fixed(NOW, ZoneOffset.UTC),
            APNS.baseUrl(),
            "KEYID12345",
            "TEAMID1234",
            "vn.anlogistics.tms.driver",
            pem(keys));

    @Test
    void PLT03_sendsAlertWithProviderTokenTopicPriorityAndExpiry() throws Exception {
        APNS.stubFor(post("/3/device/" + TOKEN).willReturn(status(200)));

        assertThat(send(true, Duration.ofMinutes(5))).isEqualTo(PushResult.SENT);

        APNS.verify(postRequestedFor(urlEqualTo("/3/device/" + TOKEN))
                .withHeader("apns-topic", equalTo("vn.anlogistics.tms.driver"))
                .withHeader("apns-push-type", equalTo("alert"))
                .withHeader("apns-priority", equalTo("10"))
                .withHeader(
                        "apns-expiration",
                        equalTo(Long.toString(NOW.plusSeconds(300).getEpochSecond())))
                .withHeader("authorization", matching("bearer [\\w-]+\\.[\\w-]+\\.[\\w-]+")));
        var request =
                APNS.findAll(postRequestedFor(urlEqualTo("/3/device/" + TOKEN))).getFirst();
        assertThat(request.getBodyAsString())
                .contains("\"type\":\"TRIP_DISPATCHED\"", "Bạn có chuyến mới")
                .doesNotContain("Nguyễn", "phone");
        assertSignatureValid(request.getHeader("authorization").substring("bearer ".length()));
    }

    @Test
    void PLT03_unregisteredAndBadTokenAreReportedForRemoval() {
        APNS.stubFor(post("/3/device/" + TOKEN).willReturn(status(410).withBody("{\"reason\":\"Unregistered\"}")));
        assertThat(send(false, Duration.ofHours(1))).isEqualTo(PushResult.GONE);

        APNS.stubFor(post("/3/device/" + TOKEN).willReturn(status(400).withBody("{\"reason\":\"BadDeviceToken\"}")));
        assertThat(send(false, Duration.ofHours(1))).isEqualTo(PushResult.GONE);
    }

    @Test
    void PLT03_otherErrorsAreFailuresNotRemovals() {
        for (int code : new int[] {403, 429, 500}) {
            APNS.stubFor(post("/3/device/" + TOKEN).willReturn(status(code)));
            assertThat(send(false, Duration.ofHours(1))).isEqualTo(PushResult.FAILED);
        }
        APNS.stubFor(post("/3/device/" + TOKEN)
                .willReturn(aResponse().withStatus(400).withBody("{\"reason\":\"PayloadEmpty\"}")));
        assertThat(send(false, Duration.ofHours(1))).isEqualTo(PushResult.FAILED);
    }

    @Test
    void PLT03_handlesOnlyApnsSubscriptions() {
        assertThat(sender.supports(IdentityApi.PushChannel.APNS)).isTrue();
        assertThat(sender.supports(IdentityApi.PushChannel.WEB_PUSH)).isFalse();
    }

    private PushResult send(boolean urgent, Duration ttl) {
        return sender.send(
                IdentityApi.PushSubscription.apns(UUID.randomUUID(), TOKEN),
                new PushMessage("TRIP_DISPATCHED", UUID.randomUUID(), "Bạn có chuyến mới"),
                new Delivery(urgent, ttl));
    }

    private void assertSignatureValid(String jwt) throws GeneralSecurityException {
        String[] parts = jwt.split("\\.");
        var header = new String(Base64.getUrlDecoder().decode(parts[0]), StandardCharsets.UTF_8);
        var claims = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
        assertThat(header).contains("\"alg\":\"ES256\"", "\"kid\":\"KEYID12345\"");
        assertThat(claims).contains("\"iss\":\"TEAMID1234\"", "\"iat\":" + NOW.getEpochSecond());
        var verifier = Signature.getInstance("SHA256withECDSAinP1363Format");
        verifier.initVerify((ECPublicKey) keys.getPublic());
        verifier.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.UTF_8));
        assertThat(verifier.verify(Base64.getUrlDecoder().decode(parts[2]))).isTrue();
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

    /** Dạng tệp {@code .p8} Apple cấp: PEM PKCS#8. */
    private static String pem(KeyPair keys) {
        return "-----BEGIN " + "PRIVATE KEY-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.UTF_8))
                        .encodeToString(keys.getPrivate().getEncoded())
                + "\n-----END " + "PRIVATE KEY-----\n";
    }
}
