package vn.anlogistics.tms.masterdata.infrastructure;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.status;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import java.time.Duration;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import vn.anlogistics.tms.masterdata.domain.LatLng;
import vn.anlogistics.tms.masterdata.infrastructure.GeocodingProvider.AddressCandidate;

/** Mẫu phản hồi theo tài liệu công khai của Vietmap; thay bằng phản hồi thật trước khi chốt ADR-15. */
class VietmapGeocodingProviderTest {

    @RegisterExtension
    static final WireMockExtension API = WireMockExtension.newInstance().build();

    /** Giới hạn gồm cả lúc đọc nội dung; lần đầu nạp bộ đọc JSON trên máy bận có thể mất hơn nửa giây. */
    private static VietmapGeocodingProvider provider() {
        return provider(Duration.ofSeconds(10));
    }

    private static VietmapGeocodingProvider provider(Duration timeout) {
        return new VietmapGeocodingProvider(API.baseUrl(), "test-key", timeout);
    }

    @Test
    void resolvesCoordinatesForAtMostFiveResults() {
        var items = IntStream.range(0, 8)
                .mapToObj(i -> "{\"ref_id\":\"auto:%d\",\"name\":\"N%d\",\"display\":\"D%d\",\"boundaries\":[]}"
                        .formatted(i, i, i))
                .collect(Collectors.joining(",", "[", "]"));
        API.stubFor(get(urlPathEqualTo("/api/autocomplete/v4")).willReturn(okJson(items)));
        API.stubFor(get(urlPathEqualTo("/api/place/v4"))
                .willReturn(okJson("{\"display\":\"D\",\"lat\":10.7592,\"lng\":106.6759,\"ward\":\"W\"}")));

        var found = provider().search("trần phú & co", new LatLng(10.76, 106.67), null);

        assertThat(found).hasSize(5);
        assertThat(found.getFirst()).isEqualTo(new AddressCandidate("N0", "D0", 10.7592, 106.6759, "VIETMAP"));
        API.verify(5, getRequestedFor(urlPathEqualTo("/api/place/v4")));
        API.verify(getRequestedFor(urlPathEqualTo("/api/autocomplete/v4"))
                .withQueryParam("text", equalTo("trần phú & co"))
                .withQueryParam("focus", equalTo("10.76,106.67"))
                .withQueryParam("apikey", equalTo("test-key")));
    }

    @Test
    void anyProviderFailureGivesNoSuggestions() {
        var failures = List.of(okJson("[]"), status(401), status(423), status(429), status(500));
        for (var response : failures) {
            API.stubFor(get(urlPathEqualTo("/api/autocomplete/v4")).willReturn(response));
            assertThat(provider().search("tran phu", null, null)).isEmpty();
        }
    }

    @Test
    void aProviderThatDoesNotAnswerInTimeGivesNoSuggestions() {
        API.stubFor(get(urlPathEqualTo("/api/autocomplete/v4"))
                .willReturn(okJson("[]").withFixedDelay(1500)));

        assertThat(provider(Duration.ofMillis(500)).search("tran phu", null, null))
                .isEmpty();
    }

    @Test
    void aServerErrorIsRetriedOnceButAQuotaRefusalIsNot() {
        API.stubFor(get(urlPathEqualTo("/api/autocomplete/v4")).willReturn(status(503)));
        provider().search("tran phu", null, null);
        API.verify(2, getRequestedFor(urlPathEqualTo("/api/autocomplete/v4")));

        API.resetRequests();
        API.stubFor(get(urlPathEqualTo("/api/autocomplete/v4")).willReturn(status(429)));
        provider().search("tran phu", null, null);
        API.verify(1, getRequestedFor(urlPathEqualTo("/api/autocomplete/v4")));
    }

    @Test
    void aPlaceWithoutCoordinatesGivesNoSuggestions() {
        API.stubFor(get(urlPathEqualTo("/api/autocomplete/v4"))
                .willReturn(okJson("[{\"ref_id\":\"auto:1\",\"name\":\"N\",\"display\":\"D\"}]")));
        API.stubFor(get(urlPathEqualTo("/api/place/v4")).willReturn(okJson("{\"display\":\"D\"}")));

        assertThat(provider().search("tran phu", null, null)).isEmpty();
    }

    @Test
    void reverseReturnsTheNearestAddressAtThePinnedPoint() {
        API.stubFor(get(urlPathEqualTo("/api/reverse/v4"))
                .willReturn(okJson("[{\"ref_id\":\"vm:1\",\"name\":\"197 Trần Phú\",\"display\":\"197 Trần Phú, Q5\","
                        + "\"lat\":1.0,\"lng\":2.0}]")));

        assertThat(provider().reverse(new LatLng(10.75, 106.67)))
                .contains(new AddressCandidate("197 Trần Phú", "197 Trần Phú, Q5", 10.75, 106.67, "VIETMAP"));

        API.stubFor(get(urlPathEqualTo("/api/reverse/v4")).willReturn(status(500)));
        assertThat(provider().reverse(new LatLng(10.75, 106.67))).isEmpty();
    }
}
