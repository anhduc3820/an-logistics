package vn.anlogistics.tms.masterdata.infrastructure;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import vn.anlogistics.tms.masterdata.domain.LatLng;

/**
 * Tìm địa chỉ qua Vietmap Maps API v4 (ADR-15). {@code autocomplete} không trả toạ độ nên gọi thêm {@code place} cho
 * tối đa {@value #MAX_RESULTS} kết quả đầu. Lỗi 5xx hoặc hết giờ thử lại một lần; bị từ chối (4xx, hết hạn mức) thì
 * không, vì chỉ tốn thêm giao dịch.
 * Nhà cung cấp lỗi thì không có gợi ý, điều phối đặt ghim tay.
 */
@Component
@ConditionalOnProperty(name = "tms.geocoding.provider", havingValue = "vietmap")
class VietmapGeocodingProvider implements GeocodingProvider {

    static final int MAX_RESULTS = 5;
    private static final String PROVIDER = "VIETMAP";
    private static final Logger log = LoggerFactory.getLogger(VietmapGeocodingProvider.class);

    private final RestClient http;
    private final String apiKey;
    private final CircuitBreaker breaker = CircuitBreaker.of(
            "vietmap-geocoding",
            CircuitBreakerConfig.custom()
                    .slidingWindowSize(10)
                    .minimumNumberOfCalls(5)
                    .waitDurationInOpenState(Duration.ofSeconds(30))
                    .build());

    private final Retry retry = Retry.of(
            "vietmap-geocoding",
            RetryConfig.custom()
                    .maxAttempts(2)
                    .waitDuration(Duration.ofMillis(200))
                    .retryExceptions(HttpServerErrorException.class, ResourceAccessException.class)
                    .build());

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Hit(@JsonProperty("ref_id") String refId, String name, String display) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Place(double lat, double lng) {}

    @Autowired
    VietmapGeocodingProvider(
            @Value("${tms.geocoding.vietmap.base-url:https://maps.vietmap.vn}") String baseUrl,
            @Value("${tms.geocoding.vietmap.api-key}") String apiKey) {
        this(baseUrl, apiKey, Duration.ofSeconds(3));
    }

    VietmapGeocodingProvider(String baseUrl, String apiKey, Duration timeout) {
        if (apiKey.isBlank()) {
            throw new IllegalStateException("Thiếu tms.geocoding.vietmap.api-key khi provider=vietmap");
        }
        var factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(timeout).build());
        factory.setReadTimeout(timeout);
        this.http =
                RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
        this.apiKey = apiKey;
    }

    @Override
    @Cacheable(
            cacheNames = "geocode",
            key = "T(vn.anlogistics.tms.shared.CacheKeys).global(#query.trim().toLowerCase() + '|' + #near)",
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
            Hit[] hits = breaker.executeSupplier(() -> retrying(() -> http.get()
                    .uri("/api/reverse/v4?apikey={key}&lat={lat}&lng={lng}", apiKey, point.lat(), point.lng())
                    .retrieve()
                    .body(Hit[].class)));
            if (hits == null || hits.length == 0) {
                return Optional.empty();
            }
            return Optional.of(
                    new AddressCandidate(hits[0].name(), hits[0].display(), point.lat(), point.lng(), PROVIDER));
        } catch (RuntimeException e) {
            log.warn("geocode_reverse_failed error={}", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    private List<AddressCandidate> fetch(String query, @Nullable LatLng near) {
        Hit[] hits = retrying(() -> http.get()
                .uri(uri -> {
                    uri.path("/api/autocomplete/v4")
                            .queryParam("apikey", "{key}")
                            .queryParam("text", "{text}");
                    if (near != null) {
                        uri.queryParam("focus", near.lat() + "," + near.lng());
                    }
                    return uri.build(apiKey, query);
                })
                .retrieve()
                .body(Hit[].class));
        if (hits == null) {
            return List.of();
        }
        return Arrays.stream(hits).limit(MAX_RESULTS).map(this::locate).toList();
    }

    private AddressCandidate locate(Hit hit) {
        Place place = Objects.requireNonNull(retrying(() -> http.get()
                .uri("/api/place/v4?apikey={key}&refid={ref}", apiKey, hit.refId())
                .retrieve()
                .body(Place.class)));
        return new AddressCandidate(hit.name(), hit.display(), place.lat(), place.lng(), PROVIDER);
    }

    private <T> T retrying(Supplier<T> call) {
        return Retry.decorateSupplier(retry, call).get();
    }
}
