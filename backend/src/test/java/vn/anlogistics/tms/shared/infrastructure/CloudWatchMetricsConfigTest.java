package vn.anlogistics.tms.shared.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.micrometer.cloudwatch2.CloudWatchMeterRegistry;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.composite.CompositeMeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import software.amazon.awssdk.services.cloudwatch.CloudWatchAsyncClient;
import software.amazon.awssdk.services.cloudwatch.model.Dimension;
import software.amazon.awssdk.services.cloudwatch.model.PutMetricDataRequest;
import software.amazon.awssdk.services.cloudwatch.model.PutMetricDataResponse;

/**
 * Số đo đẩy lên CloudWatch (tab 8 § Giám sát và cảnh báo): chỉ vài số đo {@code tms.*} cần cảnh báo để giữ chi phí
 * thấp. Tên và chiều ở đây là thứ cảnh báo trong {@code infra/terraform} dựa vào.
 */
class CloudWatchMetricsConfigTest {

    private final RecordingClient client = new RecordingClient();
    private final CloudWatchMeterRegistry cloudWatch = CloudWatchMetricsConfig.registry("TMS/App", "staging", client);

    @Test
    void onlyTmsMetersReachCloudWatch() {
        cloudWatch.gauge("tms.events.failed", new AtomicLong());
        cloudWatch.counter("tms.cache.errors");
        cloudWatch.gauge("jvm.memory.used", new AtomicLong());
        cloudWatch.timer("http.server.requests");
        cloudWatch.gauge("hikaricp.connections", new AtomicLong());
        cloudWatch.gauge("system.cpu.usage", new AtomicLong());

        assertThat(cloudWatch.getMeters())
                .extracting(Meter::getId)
                .extracting(Meter.Id::getName)
                .containsExactlyInAnyOrder("tms.events.failed", "tms.cache.errors");
    }

    @Test
    void otherRegistriesStillSeeEveryMeter() {
        var simple = new SimpleMeterRegistry();
        var composite = new CompositeMeterRegistry().add(simple).add(cloudWatch);

        composite.counter("http.server.requests").increment();

        assertThat(simple.find("http.server.requests").counter()).isNotNull();
        assertThat(cloudWatch.find("http.server.requests").counter()).isNull();
    }

    @Test
    void publishedNamesAndDimensionsAreWhatTheAlarmsUse() {
        var failed = new AtomicLong(2);
        var unavailable = new AtomicLong(1);
        cloudWatch.gauge("tms.events.failed", failed);
        cloudWatch.gauge("tms.redis.unavailable", unavailable);
        cloudWatch.counter("tms.cache.errors").increment();

        cloudWatch.close(); // đẩy phần còn lại
        java.lang.ref.Reference.reachabilityFence(failed);
        java.lang.ref.Reference.reachabilityFence(unavailable);

        var data = client.requests.stream()
                .peek(request -> assertThat(request.namespace()).isEqualTo("TMS/App"))
                .flatMap(request -> request.metricData().stream())
                .toList();
        assertThat(data)
                .extracting(datum -> datum.metricName())
                .contains("tms.events.failed.value", "tms.redis.unavailable.value", "tms.cache.errors.count");
        assertThat(data)
                .allSatisfy(datum -> assertThat(datum.dimensions())
                        .containsExactly(
                                Dimension.builder().name("env").value("staging").build()));
    }

    @Test
    void redisGaugeIsZeroWhenPingSucceeds() {
        var connection = mock(RedisConnection.class);
        when(connection.ping()).thenReturn("PONG");
        var factory = mock(RedisConnectionFactory.class);
        when(factory.getConnection()).thenReturn(connection);

        assertThat(redisGauge(factory)).isZero();
    }

    @Test
    void redisGaugeIsOneWhenRedisCannotBeReached() {
        var factory = mock(RedisConnectionFactory.class);
        when(factory.getConnection()).thenThrow(new RedisConnectionFailureException("down"));

        assertThat(redisGauge(factory)).isEqualTo(1);
    }

    private static double redisGauge(RedisConnectionFactory factory) {
        var meters = new SimpleMeterRegistry();
        CloudWatchMetricsConfig.redisAvailability(factory).bindTo(meters);
        return meters.get("tms.redis.unavailable").gauge().value();
    }

    private static final class RecordingClient implements CloudWatchAsyncClient {

        private final List<PutMetricDataRequest> requests = new CopyOnWriteArrayList<>(new ArrayList<>());

        @Override
        public CompletableFuture<PutMetricDataResponse> putMetricData(PutMetricDataRequest request) {
            requests.add(request);
            return CompletableFuture.completedFuture(
                    PutMetricDataResponse.builder().build());
        }

        @Override
        public String serviceName() {
            return "cloudwatch";
        }

        @Override
        public void close() {}
    }
}
