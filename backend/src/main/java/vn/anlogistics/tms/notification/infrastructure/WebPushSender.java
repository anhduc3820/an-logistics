package vn.anlogistics.tms.notification.infrastructure;

import com.zerodeplibs.webpush.PushSubscription;
import com.zerodeplibs.webpush.VAPIDKeyPair;
import com.zerodeplibs.webpush.VAPIDKeyPairs;
import com.zerodeplibs.webpush.httpclient.StandardHttpClientRequestPreparer;
import com.zerodeplibs.webpush.key.PrivateKeySources;
import com.zerodeplibs.webpush.key.PublicKeySources;
import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Base64;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;
import vn.anlogistics.tms.identity.IdentityApi;
import vn.anlogistics.tms.identity.IdentityApi.PushChannel;
import vn.anlogistics.tms.notification.application.PushSender;

/** Gửi Web Push thật: mã hoá RFC 8291 ({@code aes128gcm}) và ký VAPID bằng zerodep-web-push-java (ADR-16). */
@Component
@Order(0) // bản của một kênh đứng trước bản giả/không gửi, vốn nhận mọi kênh
@ConditionalOnProperty(name = "tms.push.sender", havingValue = "webpush")
class WebPushSender implements PushSender {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(3);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(5);

    private final HttpClient http;
    private final VAPIDKeyPair vapid;
    private final String subject;
    private final ObjectMapper json = new ObjectMapper();

    @Autowired
    WebPushSender(
            @Value("${tms.push.vapid.public-key}") String publicKey,
            @Value("${tms.push.vapid.private-key}") String privateKey,
            @Value("${tms.push.vapid.subject}") String subject) {
        this(HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build(), publicKey, privateKey, subject);
    }

    /** @param publicKey điểm không nén 65 byte, base64url; @param privateKey PKCS#8, base64 */
    WebPushSender(HttpClient http, String publicKey, String privateKey, String subject) {
        this.http = http;
        this.vapid = VAPIDKeyPairs.of(
                PrivateKeySources.ofPKCS8Bytes(Base64.getDecoder().decode(privateKey)),
                PublicKeySources.ofUncompressedBytes(Base64.getUrlDecoder().decode(publicKey)));
        this.subject = subject;
    }

    @Override
    public boolean supports(PushChannel channel) {
        return channel == PushChannel.WEB_PUSH;
    }

    @Override
    public PushResult send(IdentityApi.PushSubscription to, PushMessage message, Delivery delivery) {
        var subscription = new PushSubscription();
        subscription.setEndpoint(to.endpoint());
        var keys = new PushSubscription.Keys();
        keys.setP256dh(to.p256dh());
        keys.setAuth(to.auth());
        subscription.setKeys(keys);

        var builder = StandardHttpClientRequestPreparer.getBuilder()
                .pushSubscription(subscription)
                .vapidJWTExpiresAfter(15, TimeUnit.MINUTES)
                .vapidJWTSubject(subject)
                .pushMessage(json.writeValueAsString(message))
                .ttl(delivery.ttl().toSeconds(), TimeUnit.SECONDS);
        if (delivery.urgent()) {
            builder.urgencyHigh();
        }
        var request =
                builder.build(vapid).toRequestBuilder().timeout(REQUEST_TIMEOUT).build();
        try {
            int status =
                    http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
            if (status == 404 || status == 410) {
                return PushResult.GONE;
            }
            return status / 100 == 2 ? PushResult.SENT : PushResult.FAILED;
        } catch (IOException e) {
            return PushResult.FAILED;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return PushResult.FAILED;
        }
    }
}
