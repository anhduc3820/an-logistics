package vn.anlogistics.tms.notification.infrastructure;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;
import vn.anlogistics.tms.identity.IdentityApi;
import vn.anlogistics.tms.identity.IdentityApi.PushChannel;
import vn.anlogistics.tms.notification.application.PushSender;

/**
 * Gửi thông báo tới vỏ iOS qua APNs (P23-T03, Đ-55): HTTP/2 và mã xác thực JWT ES256 ký bằng khoá {@code .p8}, đều có
 * sẵn trong JDK nên không thêm thư viện. Khoá, mã thiết bị không được ghi log.
 */
@Component
@Order(0) // bản của một kênh đứng trước bản giả/không gửi, vốn nhận mọi kênh
@ConditionalOnProperty(name = "tms.push.apns.enabled", havingValue = "true")
class ApnsPushSender implements PushSender {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(3);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(5);
    /** Apple từ chối mã cũ hơn 1 giờ và cũng từ chối đổi mã quá thường xuyên: dùng lại 50 phút. */
    private static final Duration TOKEN_LIFETIME = Duration.ofMinutes(50);

    private static final Base64.Encoder URL = Base64.getUrlEncoder().withoutPadding();

    private final HttpClient http;
    private final Clock clock;
    private final String baseUrl;
    private final String keyId;
    private final String teamId;
    private final String topic;
    private final PrivateKey key;
    private final ObjectMapper json = new ObjectMapper();

    private String cachedToken = "";
    private Instant cachedAt = Instant.MIN;

    @Autowired
    ApnsPushSender(
            Clock clock,
            @Value("${tms.push.apns.base-url:https://api.push.apple.com}") String baseUrl,
            @Value("${tms.push.apns.key-id}") String keyId,
            @Value("${tms.push.apns.team-id}") String teamId,
            @Value("${tms.push.apns.topic}") String topic,
            @Value("${tms.push.apns.private-key}") String privateKey) {
        this(
                HttpClient.newBuilder()
                        .version(HttpClient.Version.HTTP_2)
                        .connectTimeout(CONNECT_TIMEOUT)
                        .build(),
                clock,
                baseUrl,
                keyId,
                teamId,
                topic,
                privateKey);
    }

    /** @param privateKey nội dung tệp {@code .p8} (PEM) hoặc chỉ phần PKCS#8 base64 */
    ApnsPushSender(
            HttpClient http,
            Clock clock,
            String baseUrl,
            String keyId,
            String teamId,
            String topic,
            String privateKey) {
        this.http = http;
        this.clock = clock;
        this.baseUrl = baseUrl;
        this.keyId = keyId;
        this.teamId = teamId;
        this.topic = topic;
        this.key = parseKey(privateKey);
    }

    @Override
    public boolean supports(PushChannel channel) {
        return channel == PushChannel.APNS;
    }

    @Override
    public PushResult send(IdentityApi.PushSubscription to, PushMessage message, Delivery delivery) {
        String deviceToken = to.apnsToken();
        if (deviceToken == null) {
            return PushResult.FAILED;
        }
        Map<String, Object> payload = Map.of(
                "aps", Map.of("alert", Map.of("title", message.title()), "sound", "default"),
                "type", message.type(),
                "tripId", message.tripId() == null ? "" : message.tripId().toString());
        long expiration = clock.instant().plus(delivery.ttl()).getEpochSecond();
        var request = HttpRequest.newBuilder(URI.create(baseUrl + "/3/device/" + deviceToken))
                .timeout(REQUEST_TIMEOUT)
                .header("authorization", "bearer " + providerToken())
                .header("apns-topic", topic)
                .header("apns-push-type", "alert")
                .header("apns-priority", delivery.urgent() ? "10" : "5")
                .header("apns-expiration", Long.toString(expiration))
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload)))
                .build();
        try {
            var response = http.send(request, HttpResponse.BodyHandlers.ofString());
            int status = response.statusCode();
            if (status / 100 == 2) {
                return PushResult.SENT;
            }
            if (status == 410 || (status == 400 && response.body().contains("BadDeviceToken"))) {
                return PushResult.GONE;
            }
            return PushResult.FAILED;
        } catch (IOException e) {
            return PushResult.FAILED;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return PushResult.FAILED;
        }
    }

    private synchronized String providerToken() {
        Instant now = clock.instant();
        if (cachedToken.isEmpty() || now.isAfter(cachedAt.plus(TOKEN_LIFETIME))) {
            String header = URL.encodeToString(json.writeValueAsString(Map.of("alg", "ES256", "kid", keyId))
                    .getBytes(StandardCharsets.UTF_8));
            String claims =
                    URL.encodeToString(json.writeValueAsString(Map.of("iss", teamId, "iat", now.getEpochSecond()))
                            .getBytes(StandardCharsets.UTF_8));
            String signingInput = header + "." + claims;
            cachedToken = signingInput + "." + URL.encodeToString(sign(signingInput));
            cachedAt = now;
        }
        return cachedToken;
    }

    private byte[] sign(String input) {
        try {
            // JWT ES256 dùng chữ ký r‖s 64 byte, không phải DER
            var signature = Signature.getInstance("SHA256withECDSAinP1363Format");
            signature.initSign(key);
            signature.update(input.getBytes(StandardCharsets.UTF_8));
            return signature.sign();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Không ký được mã APNs", e);
        }
    }

    private static PrivateKey parseKey(String privateKey) {
        String base64 = privateKey.replaceAll("-----[A-Z ]+-----", "").replaceAll("\\s", "");
        try {
            return java.security.KeyFactory.getInstance("EC")
                    .generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(base64)));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("Khoá APNs (.p8) không đọc được", e);
        }
    }
}
