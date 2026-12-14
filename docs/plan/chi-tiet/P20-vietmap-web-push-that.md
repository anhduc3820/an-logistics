# P20 · Vietmap và Web Push thật – Kế hoạch chi tiết

> **For agentic workers:** REQUIRED SUB-SKILL: dùng superpowers:executing-plans để làm từng task. Bước dùng ô đánh dấu (`- [ ]`).

**Trạng thái:** đang làm; chủ dự án yêu cầu "làm lần lượt hết P20" (2026-12-14), coi như duyệt cả L1–L4.

**Goal:** Ứng dụng gửi được Web Push thật, tìm được địa chỉ qua Vietmap, và không nạp adapter giả ở môi trường `prod`.

**Architecture:** Mỗi adapter chọn bằng một khoá cấu hình (`none` | giả | thật); mặc định `none`. Adapter nằm trong `infrastructure/` của phân hệ sở hữu, gọi ngoài qua `RestClient` / JDK `HttpClient`. Khoá bí mật đặt tay trong SSM, `render-env.sh` chép vào `.env`.

**Tech Stack:** Java 25, Spring Boot 4.1, resilience4j 2.4.0, zerodep-web-push-java 2.1.5, WireMock 3.13.2 (phạm vi test).

## Global Constraints

- Không lưu khoá API hay khoá VAPID trong kho, không ghi khoá, endpoint đăng ký đẩy hay toạ độ ra log.
- Nội dung thông báo chỉ có `{type, tripId, title}`; TTL 1 giờ cho chuyến, 5 phút cho SOS; `Urgency: high` cho SOS và huỷ chuyến; 404/410 thì xoá đăng ký (`docs/06-tich-hop-ben-ngoai.md:64`).
- API `v1` chỉ thêm; `api/openapi.yaml` commit cùng thay đổi.
- `domain/` không import Spring; `ApplicationModules.verify()` phải xanh.
- Máy không có Docker: `*IT` chỉ chạy trên CI.

## Căn cứ

| Việc | Trích dẫn |
| --- | --- |
| Năm điểm tích hợp, interface, bản giả lập | `docs/06-tich-hop-ben-ngoai.md:1-11` |
| GSHT: `fetch`, `distanceKm`, ghép xe, retry, 1% dữ liệu gốc, câu hỏi nhà cung cấp | `docs/06-tich-hop-ben-ngoai.md:13-40` |
| Tìm địa chỉ: `search`, `reverse`, khoá ở máy chủ, cache `geocode` | `docs/06-tich-hop-ben-ngoai.md:42-54` |
| Web Push | `docs/06-tich-hop-ben-ngoai.md:64-69`, `docs/05-ung-dung-tai-xe.md:141-146` |
| Kiểm thử tích hợp bằng WireMock | `docs/06-tich-hop-ben-ngoai.md:84` |
| Thử trên thiết bị | `docs/05-ung-dung-tai-xe.md:179` |
| `GET /geocode` (`order.write`), `/driver/bootstrap`, `/driver/push-subscriptions` | `docs/04-api-su-kien.md:93`, `:156`, `:163` |
| Khoá trong SSM | `docs/08-ha-tang-van-hanh.md:25` |
| Tiêu chí chọn thư viện và nhà cung cấp | `docs/adr/ADR-16-*.md`, `ADR-15-*.md`, `ADR-08-*.md` |

## Hiện trạng và khảo sát (2026-12-14)

1. `FakeGeocodingProvider` và `InMemoryPushSender` là `@Component` không điều kiện: luôn được nạp, kể cả ở `prod`.
2. `VehiclePositionProvider.distanceKm` **không được gọi ở đâu**: `TripCompletedListener` chỉ tính từ điểm đã lưu (`TrackingLocationStore.deviceDistanceKm`). Tab 6 yêu cầu dùng quãng đường nhà cung cấp trước (`:35`).
3. `VITE_VAPID_PUBLIC_KEY` được nhúng lúc build, trong khi một gói phát hành dùng cho cả `staging` và `prod` (`infra/bin/deploy.sh`).
4. Không có profile `prod`: `staging` và `prod` đều chạy profile `aws`, phân biệt bằng `TMS_ENV`.
5. Vietmap v4 (`autocomplete/v4`, `search/v4`) **không trả toạ độ**; phải gọi `place/v4?refid=` cho từng kết quả. Không thấy session token. Hạn mức miễn phí ghi 60.000 giao dịch (không thấy ghi theo tháng hay một lần); không thấy điều khoản lưu kết quả.
6. `andreblanke/webpush-java` (gói `dev.blanke.webpush`) đã lưu trữ từ 2024-10-30: loại theo tiêu chí ADR-16.
7. Không tìm thấy API công khai của Vietmap cho vị trí xe (GSHT). Phải hỏi qua đầu mối.
8. Web quản trị chưa đăng ký Web Push cho điều phối (`docs/06-tich-hop-ben-ngoai.md:68`); P20 không làm, ghi thành việc riêng.

## Lệch so với đặc tả (cần chủ dự án duyệt)

| # | Chỗ lệch | Đề xuất | Ghi vào |
| --- | --- | --- | --- |
| L1 | P20 ghi "profile `prod`"; mã không có profile đó | Cổng chặn theo `tms.env=prod` | sửa file phase |
| L2 | `GeocodingProvider` trả toạ độ ngay; Vietmap cần thêm lần gọi | Máy chủ gọi `place/v4` cho tối đa 5 kết quả đầu (6 giao dịch mỗi lần tìm); không đổi API, không đổi giao diện | ADR-15 § Kết quả |
| L3 | Chọn thư viện Web Push | zerodep-web-push-java 2.1.5 (MIT, Java 11+) | ADR-16 |
| L4 | Khoá công khai VAPID lấy lúc chạy, không nhúng lúc build | Thêm `vapidPublicKey` vào `/driver/bootstrap` | Đ-52, tab 4 |

## Việc bị chặn (không lập bước)

| Việc | Chờ gì |
| --- | --- |
| P20-T01: thử 50 địa chỉ, chốt ADR-15, ghi phản hồi thật cho WireMock | Khoá Vietmap Maps, 50 địa chỉ thật của khách, một nhà cung cấp để so sánh |
| P20-T02: `VietmapPositionProvider` | Đầu mối kỹ thuật, tài liệu API, tài khoản thử. Không viết mã trước khi biết dạng API |
| P20-T03: thử tay Samsung và iPhone | `staging` (P03), máy thật |
| P20-T04 | Danh sách máy của 7 tài xế, `staging` |

Thứ tự làm: A → B → C → D → E. Mỗi task một PR.

---

### Task A (P20-T01/T03, nhánh `chore/P20-adapter-selection`): chọn adapter bằng cấu hình, chặn bản giả ở `prod`

**Files:**
- Create: `backend/src/main/java/vn/anlogistics/tms/shared/FakeAdapterGuard.java`
- Create: `backend/src/test/java/vn/anlogistics/tms/shared/FakeAdapterGuardTest.java`
- Create: `backend/src/main/java/vn/anlogistics/tms/masterdata/infrastructure/NoGeocodingProvider.java`
- Create: `backend/src/main/java/vn/anlogistics/tms/notification/infrastructure/NoPushSender.java`
- Modify: `FakeGeocodingProvider.java`, `InMemoryPushSender.java`, `application.yaml`, `application-local.yaml`, `backend/src/test/resources/application-test.yaml`

**Interfaces – Produces:** `tms.geocoding.provider` = `none|fake|vietmap`; `tms.push.sender` = `none|memory|webpush`.

- [ ] **Bước 1: kiểm thử đỏ**

```java
package vn.anlogistics.tms.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class FakeAdapterGuardTest {

    @Test
    void prodRefusesEveryFakeAdapter() {
        assertRefused("tms.geocoding.provider", "fake");
        assertRefused("tms.push.sender", "memory");
        assertRefused("tms.tracking.provider", "simulated");
    }

    @Test
    void stagingMayUseFakesAndProdMayUseNone() {
        new FakeAdapterGuard(new MockEnvironment()
                .withProperty("tms.env", "staging")
                .withProperty("tms.tracking.provider", "simulated"));
        var prod = new FakeAdapterGuard(new MockEnvironment()
                .withProperty("tms.env", "prod")
                .withProperty("tms.geocoding.provider", "none"));
        assertThat(prod).isNotNull();
    }

    private static void assertRefused(String key, String value) {
        var env = new MockEnvironment().withProperty("tms.env", "prod").withProperty(key, value);
        assertThatThrownBy(() -> new FakeAdapterGuard(env))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(key);
    }
}
```

- [ ] **Bước 2:** `cd backend; ./mvnw test "-Dtest=FakeAdapterGuardTest"` → đỏ (chưa có lớp).
- [ ] **Bước 3: mã**

```java
package vn.anlogistics.tms.shared;

import java.util.Map;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/** Không cho ứng dụng khởi động ở prod khi còn cấu hình bản giả lập của một tích hợp (P20). */
@Component
class FakeAdapterGuard {

    private static final Map<String, String> FAKES = Map.of(
            "tms.geocoding.provider", "fake",
            "tms.push.sender", "memory",
            "tms.tracking.provider", "simulated");

    FakeAdapterGuard(Environment environment) {
        if (!"prod".equals(environment.getProperty("tms.env"))) {
            return;
        }
        FAKES.forEach((key, fake) -> {
            if (fake.equals(environment.getProperty(key))) {
                throw new IllegalStateException("Môi trường prod không được dùng bản giả: " + key + "=" + fake);
            }
        });
    }
}
```

`NoGeocodingProvider` (điều phối vẫn đặt ghim tay, ADR-15):

```java
@Component
@ConditionalOnProperty(name = "tms.geocoding.provider", havingValue = "none", matchIfMissing = true)
class NoGeocodingProvider implements GeocodingProvider {
    @Override
    public List<AddressCandidate> search(String query, @Nullable LatLng near, @Nullable String sessionToken) {
        return List.of();
    }

    @Override
    public Optional<AddressCandidate> reverse(LatLng point) {
        return Optional.empty();
    }
}
```

`NoPushSender`:

```java
@Component
@ConditionalOnProperty(name = "tms.push.sender", havingValue = "none", matchIfMissing = true)
class NoPushSender implements PushSender {
    @Override
    public PushResult send(IdentityApi.PushSubscription to, PushMessage message, Delivery delivery) {
        return PushResult.FAILED;
    }
}
```

Thêm `@ConditionalOnProperty(name = "tms.geocoding.provider", havingValue = "fake")` vào `FakeGeocodingProvider` và `@ConditionalOnProperty(name = "tms.push.sender", havingValue = "memory")` vào `InMemoryPushSender`.

`application.yaml`, dưới `tms:`:

```yaml
  geocoding:
    provider: ${TMS_GEOCODING_PROVIDER:none}   # none | fake | vietmap
  push:
    sender: ${TMS_PUSH_SENDER:none}            # none | memory | webpush
```

`application-local.yaml` và `application-test.yaml`, gộp vào khối `tms:` sẵn có: `geocoding.provider: fake`, `push.sender: memory`.

- [ ] **Bước 4:** `./mvnw verify -DskipITs` → xanh. `EndpointPermissionIT` gọi `/geocode` nên chạy với `fake` từ profile `test`; CI xác nhận.
- [ ] **Bước 5:** commit `chore(shared): P20 chọn adapter bằng cấu hình, prod cấm bản giả (MDM-06, PLT-03)`.

---

### Task B (P20-T03, nhánh `feat/PLT-03-web-push`): `WebPushSender`

**Files:**
- Create: `backend/src/main/java/vn/anlogistics/tms/notification/infrastructure/WebPushSender.java`
- Create: `backend/src/test/java/vn/anlogistics/tms/notification/infrastructure/WebPushSenderTest.java`
- Modify: `backend/pom.xml`, `application.yaml`, `docs/adr/ADR-16-thu-vien-web-push.md`, `docs/11-adr.md`

**Interfaces – Consumes:** `PushSender`, `IdentityApi.PushSubscription(UUID id, String endpoint, String p256dh, String auth)`.
**Produces:** `tms.push.vapid.public-key` (65 byte, base64url), `private-key` (PKCS#8 base64), `subject` (`mailto:` hoặc `https:`).

- [ ] **Bước 1:** thêm vào `pom.xml`: `com.zerodeplibs:zerodep-web-push-java:2.1.5`; `org.wiremock:wiremock-standalone:3.13.2` (scope test). Ghi lý do trong PR (ADR-16).
- [ ] **Bước 2: kiểm thử đỏ.** WireMock nghe HTTP nội bộ; `PushEndpoint` (chỉ nhận HTTPS) kiểm lúc đăng ký, không kiểm lúc gửi.

```java
package vn.anlogistics.tms.notification.infrastructure;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import java.net.http.HttpClient;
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
        var body = PUSH.findAll(postRequestedFor(urlEqualTo("/sub"))).getFirst().getBodyAsString();
        assertThat(body).doesNotContain("Bạn có chuyến mới");
    }

    @Test
    void goneSubscriptionsAreReportedForRemoval() {
        for (int code : new int[] {404, 410}) {
            PUSH.stubFor(post("/sub").willReturn(status(code)));
            assertThat(send(false, Duration.ofHours(1))).isEqualTo(PushResult.GONE);
        }
        PUSH.stubFor(post("/sub").willReturn(status(500)));
        assertThat(send(false, Duration.ofHours(1))).isEqualTo(PushResult.FAILED);
    }

    private PushResult send(boolean urgent, Duration ttl) {
        var auth = new byte[16];
        var subscription = new IdentityApi.PushSubscription(
                UUID.randomUUID(), PUSH.baseUrl() + "/sub", point(ecKeys()), URL.encodeToString(auth));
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
        } catch (java.security.GeneralSecurityException e) {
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
```

- [ ] **Bước 3:** `./mvnw test "-Dtest=WebPushSenderTest"` → đỏ.
- [ ] **Bước 4: mã.** Chữ ký thư viện lấy từ mã nguồn trên GitHub, chưa biên dịch thử: biên dịch đỏ thì đối chiếu với jar 2.1.5, không đổi kiểm thử. JSON tự dựng bằng `ObjectMapper` của Jackson 3 mà Boot cung cấp.

```java
@Component
@ConditionalOnProperty(name = "tms.push.sender", havingValue = "webpush")
class WebPushSender implements PushSender {

    private final HttpClient http;
    private final VAPIDKeyPair vapid;
    private final String subject;
    private final ObjectMapper json = new ObjectMapper();

    @Autowired
    WebPushSender(
            @Value("${tms.push.vapid.public-key}") String publicKey,
            @Value("${tms.push.vapid.private-key}") String privateKey,
            @Value("${tms.push.vapid.subject}") String subject) {
        this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build(), publicKey, privateKey, subject);
    }

    WebPushSender(HttpClient http, String publicKey, String privateKey, String subject) {
        this.http = http;
        this.vapid = VAPIDKeyPairs.of(
                PrivateKeySources.ofPKCS8Bytes(Base64.getDecoder().decode(privateKey)),
                PublicKeySources.ofUncompressedBytes(Base64.getUrlDecoder().decode(publicKey)));
        this.subject = subject;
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
        var request = builder.build(vapid).toRequestBuilder().timeout(Duration.ofSeconds(5)).build();
        try {
            int status = http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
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
```

`application.yaml`, dưới `tms.push`:

```yaml
    vapid:
      public-key: ${TMS_VAPID_PUBLIC_KEY:}
      private-key: ${TMS_VAPID_PRIVATE_KEY:}
      subject: ${TMS_VAPID_SUBJECT:}
```

`PushDeliveryListener` đã log khi ném lỗi nhưng không log khi nhận `FAILED`; thêm `log.warn("push_failed subscriptionId={} type={}", …)` cho nhánh đó.

- [ ] **Bước 5:** kiểm thử xanh, `./mvnw verify -DskipITs`.
- [ ] **Bước 6:** ADR-16: điền § Kết quả (phiên bản, từng tiêu chí; mục "gửi thử tới Chrome Android và Safari iOS" ghi **chưa làm**), trạng thái chỉ đổi thành "Đã chốt" sau khi thử máy thật.
- [ ] **Bước 7:** commit `feat(notification): PLT-03 gửi Web Push thật (ADR-16)`.

---

### Task C (P20-T03, nhánh `feat/PLT-03-vapid-runtime-key`): khoá công khai qua bootstrap và SSM

**Files:**
- Modify: `execution/application/GetDriverBootstrapUseCase.java` và kiểm thử của nó, `api/openapi.yaml`, `frontend/packages/api-client` (`pnpm gen:api`), `frontend/apps/driver/src/screens/DriverHomeScreen.tsx`, `frontend/apps/driver/src/pwa/pushRegistration.ts`, `frontend/apps/driver/src/vite-env.d.ts`, `infra/bin/render-env.sh`, `infra/.env.server.example`, `infra/tests/render-env.test.sh`, `docs/04-api-su-kien.md:156`, `docs/05-ung-dung-tai-xe.md:143`, `docs/dinh-chinh-dac-ta.md` (Đ-52), tài liệu vận hành (tạo và đổi khoá VAPID)

**Interfaces – Produces:** `BootstrapResult.vapidPublicKey` (`@Nullable String`, rỗng thì `null`).

- [ ] **Bước 1:** kiểm thử đỏ ở máy chủ: khoá `tms.push.vapid.public-key` có giá trị thì bootstrap trả đúng giá trị, rỗng thì `null`; ở PWA (`push.test.tsx`): `DriverHomeScreen` hiện `PushOptIn` khi `meta` có `vapidPublicKey`, ẩn khi `null`.
- [ ] **Bước 2:** thêm trường cuối vào record, tiêm `@Value("${tms.push.vapid.public-key:}") String vapidPublicKey`, trả `vapidPublicKey.isBlank() ? null : vapidPublicKey`. PWA đọc từ bootstrap đã lưu trong `meta`; bỏ hằng `VAPID_PUBLIC_KEY` và `VITE_VAPID_PUBLIC_KEY`.
- [ ] **Bước 3:** `render-env.sh`, sau dòng `put REDIS_PASSWORD` (khoá tuỳ chọn, không dùng `need`):

```bash
optional() { # tên biến, tên tham số
  if [ -n "${param[$2]:-}" ]; then put "$1" "${param[$2]}"; fi
}
optional TMS_PUSH_SENDER config/push-sender
optional TMS_VAPID_PUBLIC_KEY push/vapid-public-key
optional TMS_VAPID_PRIVATE_KEY push/vapid-private-key
optional TMS_VAPID_SUBJECT push/vapid-subject
optional TMS_GEOCODING_PROVIDER config/geocoding-provider
optional TMS_VIETMAP_API_KEY geocoding/vietmap-api-key
```

Thêm ca vào `render-env.test.sh`: không có tham số thì không có dòng; có thì dòng đúng. Chạy `bash infra/tests/render-env.test.sh`.

- [ ] **Bước 4:** tài liệu vận hành ghi lệnh tạo khoá (chủ dự án chạy, agent không đặt khoá): `openssl ecparam -name prime256v1 -genkey` rồi xuất PKCS#8 base64 và điểm công khai 65 byte; đổi khoá làm mất mọi đăng ký.
- [ ] **Bước 5:** `pnpm verify`, `./mvnw verify -DskipITs`; `api/openapi.yaml` lấy từ log CI theo CLAUDE.md. Commit `feat(execution): PLT-03 khoá VAPID công khai lấy lúc chạy (Đ-52)`.

---

### Task D (P20-T01, nhánh `feat/MDM-06-vietmap-geocoding`): `VietmapGeocodingProvider`

**Chỉ làm sau khi L2 được duyệt.** Mẫu phản hồi dưới đây lấy từ tài liệu công khai; thay bằng phản hồi thật khi có khoá, trước khi chốt ADR-15.

**Files:**
- Create: `masterdata/infrastructure/VietmapGeocodingProvider.java`, `VietmapGeocodingProviderTest.java`
- Modify: `pom.xml` (thêm dependency `io.github.resilience4j:resilience4j-spring-boot4`, đã ghim phiên bản), `application.yaml`

**Interfaces – Consumes:** `GeocodingProvider`, `AddressCandidate(String name, String addressText, double lat, double lng, String provider)`.

- [ ] **Bước 1: kiểm thử đỏ**

```java
class VietmapGeocodingProviderTest {

    @RegisterExtension
    static final WireMockExtension API = WireMockExtension.newInstance().build();

    private final VietmapGeocodingProvider provider =
            new VietmapGeocodingProvider(API.baseUrl(), "test-key", Duration.ofMillis(500));

    @Test
    void resolvesCoordinatesForAtMostFiveResults() {
        var items = IntStream.range(0, 8)
                .mapToObj(i -> "{\"ref_id\":\"auto:%d\",\"name\":\"N%d\",\"display\":\"D%d\"}".formatted(i, i, i))
                .collect(Collectors.joining(",", "[", "]"));
        API.stubFor(get(urlPathEqualTo("/api/autocomplete/v4")).willReturn(okJson(items)));
        API.stubFor(get(urlPathEqualTo("/api/place/v4"))
                .willReturn(okJson("{\"display\":\"197 Trần Phú\",\"lat\":10.7592,\"lng\":106.6759}")));

        var found = provider.search("tran phu", new LatLng(10.76, 106.67), null);

        assertThat(found).hasSize(5);
        assertThat(found.getFirst())
                .isEqualTo(new AddressCandidate("N0", "D0", 10.7592, 106.6759, "VIETMAP"));
        API.verify(5, getRequestedFor(urlPathEqualTo("/api/place/v4")));
        API.verify(getRequestedFor(urlPathEqualTo("/api/autocomplete/v4"))
                .withQueryParam("focus", equalTo("10.76,106.67"))
                .withQueryParam("apikey", equalTo("test-key")));
    }

    @Test
    void anyProviderFailureGivesNoSuggestions() {
        for (var response : List.of(okJson("[]"), status(401), status(423), status(500), okJson("[]").withFixedDelay(1500))) {
            API.stubFor(get(urlPathEqualTo("/api/autocomplete/v4")).willReturn(response));
            assertThat(provider.search("tran phu", null, null)).isEmpty();
        }
    }
}
```

- [ ] **Bước 2:** chạy → đỏ.
- [ ] **Bước 3: mã**

```java
@Component
@ConditionalOnProperty(name = "tms.geocoding.provider", havingValue = "vietmap")
class VietmapGeocodingProvider implements GeocodingProvider {

    private static final int MAX_RESULTS = 5;
    private static final Logger log = LoggerFactory.getLogger(VietmapGeocodingProvider.class);

    private final RestClient http;
    private final String apiKey;
    private final CircuitBreaker breaker = CircuitBreaker.ofDefaults("vietmap-geocoding");

    record Hit(@JsonProperty("ref_id") String refId, String name, String display) {}

    record Place(String display, double lat, double lng) {}

    @Autowired
    VietmapGeocodingProvider(
            @Value("${tms.geocoding.vietmap.base-url:https://maps.vietmap.vn}") String baseUrl,
            @Value("${tms.geocoding.vietmap.api-key}") String apiKey) {
        this(baseUrl, apiKey, Duration.ofSeconds(3));
    }

    VietmapGeocodingProvider(String baseUrl, String apiKey, Duration timeout) {
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(timeout).build());
        factory.setReadTimeout(timeout);
        this.http = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
        this.apiKey = apiKey;
    }

    @Override
    @Cacheable(
            cacheNames = "geocode",
            key = "T(vn.anlogistics.tms.shared.CacheKeys).global(#query.trim().toLowerCase())",
            unless = "#result == null || #result.isEmpty()")
    public List<AddressCandidate> search(String query, @Nullable LatLng near, @Nullable String sessionToken) {
        try {
            return breaker.executeSupplier(() -> fetch(query, near));
        } catch (RuntimeException e) {
            // thông điệp lỗi của RestClient chứa URL có apikey: chỉ ghi tên lớp
            log.warn("geocode_failed error={}", e.getClass().getSimpleName());
            return List.of();
        }
    }

    @Override
    public Optional<AddressCandidate> reverse(LatLng point) {
        try {
            var hits = breaker.executeSupplier(() -> http.get()
                    .uri("/api/reverse/v4?apikey={k}&lat={lat}&lng={lng}", apiKey, point.lat(), point.lng())
                    .retrieve()
                    .body(Hit[].class));
            return hits == null || hits.length == 0
                    ? Optional.empty()
                    : Optional.of(new AddressCandidate(
                            hits[0].name(), hits[0].display(), point.lat(), point.lng(), "VIETMAP"));
        } catch (RuntimeException e) {
            log.warn("geocode_reverse_failed error={}", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    private List<AddressCandidate> fetch(String query, @Nullable LatLng near) {
        var hits = http.get()
                .uri(uri -> {
                    uri.path("/api/autocomplete/v4").queryParam("apikey", "{k}").queryParam("text", "{t}");
                    if (near != null) {
                        uri.queryParam("focus", near.lat() + "," + near.lng());
                    }
                    return uri.build(apiKey, query);
                })
                .retrieve()
                .body(Hit[].class);
        if (hits == null) {
            return List.of();
        }
        return Arrays.stream(hits)
                .limit(MAX_RESULTS)
                .map(hit -> {
                    var place = Objects.requireNonNull(http.get()
                            .uri("/api/place/v4?apikey={k}&refid={ref}", apiKey, hit.refId())
                            .retrieve()
                            .body(Place.class));
                    return new AddressCandidate(hit.name(), hit.display(), place.lat(), place.lng(), "VIETMAP");
                })
                .toList();
    }
}
```

Các trường thừa trong phản hồi Vietmap: `spring.jackson.deserialization.fail-on-unknown-properties: true` không áp cho `RestClient.builder()` tĩnh; kiểm thử Bước 1 thêm một trường lạ (`"boundaries":[]`) vào mẫu để chắc.

`application.yaml`, dưới `tms.geocoding`: `vietmap.api-key: ${TMS_VIETMAP_API_KEY:}`.

Retry: tab 6 ghi retry cho GSHT; với ô gõ tìm thì không thử lại (mỗi lần thử tốn giao dịch và làm chậm). ADR-15 ghi "retry và circuit breaker": thêm vào § Kết quả lý do không retry, hỏi chủ dự án cùng L2.

- [ ] **Bước 4:** kiểm thử xanh, `./mvnw verify -DskipITs`. Commit `feat(masterdata): MDM-06 tìm địa chỉ qua Vietmap (ADR-15)`.

---

### Task E (P20-T02, phần không bị chặn, nhánh `fix/TRK-02-provider-distance`): dùng quãng đường của nhà cung cấp

**Files:**
- Modify: `tracking/application/TripCompletedListener.java`, `tracking/infrastructure/TrackingLocationStore.java` hoặc `DeviceStore.java`
- Test: kiểm thử đơn vị mới `tracking/application/TripCompletedListenerTest.java`

**Interfaces – Produces:** `Optional<String> DeviceStore.deviceIdOf(UUID companyId, UUID vehicleId)` (ghép đang hiệu lực, `active_to is null`).

- [ ] **Bước 1:** kiểm thử đỏ, ba ca: (1) nhà cung cấp trả số km thì `TripDistanceMeasured.total` là số đó; (2) trả rỗng thì dùng `deviceDistanceKm`; (3) ném lỗi hoặc không có nhà cung cấp (`provider=none`) thì dùng `deviceDistanceKm`.
- [ ] **Bước 2:** thêm `deviceIdOf`, tiêm `ObjectProvider<VehiclePositionProvider>` như `DevicePollJob`, sửa `distance(...)`:

```java
    private @Nullable BigDecimal distance(TripCompleted event, @Nullable Instant from, @Nullable Instant to) {
        UUID vehicleId = event.vehicleId();
        if (vehicleId == null || from == null || to == null) {
            return null;
        }
        return providerDistance(event.companyId(), vehicleId, from, to)
                .or(() -> store.deviceDistanceKm(event.companyId(), vehicleId, from, to))
                .orElse(null);
    }

    private Optional<BigDecimal> providerDistance(UUID companyId, UUID vehicleId, Instant from, Instant to) {
        var source = providers.getIfAvailable();
        if (source == null) {
            return Optional.empty();
        }
        try {
            return devices.deviceIdOf(companyId, vehicleId).flatMap(id -> source.distanceKm(id, from, to));
        } catch (RuntimeException e) {
            log.warn("provider_distance_failed error={}", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }
```

Listener chạy trong giao dịch: adapter thật (T02) phải đặt hết giờ ngắn; ghi điều này vào javadoc của `VehiclePositionProvider.distanceKm`.

- [ ] **Bước 3:** `./mvnw verify -DskipITs`; commit `fix(tracking): TRK-02 ưu tiên quãng đường của nhà cung cấp (tab 6)`.

---

## Kết thúc mỗi task

`spec-reviewer` trên diff → `tms-done-check` → commit. Hỏi trước khi push hoặc mở PR. Task đầu tiên đổi trạng thái P20 trong `docs/plan/README.md` thành `ĐANG LÀM`.

Phase P20 **không** đạt `XONG` chỉ với A–E: còn T02, thử máy thật và ba tiêu chí ra phase trên `staging`.
