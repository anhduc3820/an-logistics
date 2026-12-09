package vn.anlogistics.tms.shared;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import vn.anlogistics.tms.IntegrationTestBase;
import vn.anlogistics.tms.TestWebSecurityConfig;
import vn.anlogistics.tms.identity.TestAccounts;
import vn.anlogistics.tms.identity.infrastructure.PolicyReloader;

/**
 * TRK-01 / ADR-12 / ADR-20: tin phát sau commit tới đúng người xem qua Redis; tắt Redis thì luồng vẫn mở, API vẫn
 * đúng và chỉ mất tin (tin chỉ là gợi ý làm mới).
 */
@Import(TestWebSecurityConfig.class)
class SseStreamIT extends IntegrationTestBase {

    @LocalServerPort
    int port;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    PolicyReloader reloader;

    @Autowired
    SsePublisher publisher;

    @Autowired
    RedisConnectionFactory redis;

    private record Stream(CopyOnWriteArrayList<String> lines, AutoCloseable close) {}

    private Stream open(UUID user, UUID company) throws Exception {
        var client = HttpClient.newHttpClient();
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/stream"))
                .header("Accept", "text/event-stream")
                .header(TestWebSecurityConfig.TEST_USER_HEADER, user.toString())
                .header(TestWebSecurityConfig.TEST_COMPANY_HEADER, company.toString())
                .build();
        var response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        assertThat(response.statusCode()).isEqualTo(200);
        var lines = new CopyOnWriteArrayList<String>();
        var reader = new BufferedReader(new InputStreamReader(response.body(), StandardCharsets.UTF_8));
        Thread.ofVirtual().start(() -> {
            try {
                String line;
                while ((line = reader.readLine()) != null) {
                    lines.add(line);
                }
            } catch (java.io.IOException ignored) {
                // đóng luồng khi kết thúc ca kiểm thử
            }
        });
        // đóng InputStream, không đóng reader: BufferedReader.close() chờ khoá mà readLine() đang giữ nên sẽ treo mãi
        return new Stream(lines, response.body());
    }

    @Test
    void dispatcherReceivesTripMessageOfOwnCompanyAndOtherCompanyDoesNot() throws Exception {
        var company = jdbc.sql("select id from shared.companies where code = 'ANL'")
                .query(UUID.class)
                .single();
        var dispatcher = TestAccounts.create(jdbc, reloader, company, "DISPATCHER");
        var stream = open(dispatcher, company);
        try (var ignored = stream.close()) {
            var tripId = UUID.randomUUID().toString();
            publisher.publishAfterCommit(
                    new SseMessage(UUID.randomUUID(), SseMessage.Type.TRIP, Map.of("tripId", "of-other-company")));
            publisher.publishAfterCommit(
                    new SseMessage(company, SseMessage.Type.TRIP, Map.of("tripId", tripId, "status", "DISPATCHED")));

            await().atMost(Duration.ofSeconds(5))
                    .until(() -> stream.lines().stream().anyMatch(l -> l.contains(tripId)));
            assertThat(stream.lines()).noneMatch(l -> l.contains("of-other-company"));
            assertThat(stream.lines()).contains("event:trip");
        }
    }

    @Test
    void redisDownKeepsStreamOpenAndApiCorrect() throws Exception {
        var company = jdbc.sql("select id from shared.companies where code = 'ANL'")
                .query(UUID.class)
                .single();
        var dispatcher = TestAccounts.create(jdbc, reloader, company, "DISPATCHER");
        var stream = open(dispatcher, company);
        var docker = REDIS.getDockerClient();
        docker.pauseContainerCmd(REDIS.getContainerId()).exec();
        try (var ignored = stream.close()) {
            // không ném lỗi, tin chỉ có thể mất
            publisher.publishAfterCommit(new SseMessage(company, SseMessage.Type.TRIP, Map.of("tripId", "while-down")));

            given().port(port)
                    .header(TestWebSecurityConfig.TEST_USER_HEADER, dispatcher.toString())
                    .header(TestWebSecurityConfig.TEST_COMPANY_HEADER, company.toString())
                    .get("/api/v1/trips")
                    .then()
                    .statusCode(200);
        } finally {
            docker.unpauseContainerCmd(REDIS.getContainerId()).exec();
            await().atMost(Duration.ofSeconds(15)).ignoreExceptions().until(() -> {
                try (var connection = redis.getConnection()) {
                    return "PONG".equals(connection.ping());
                }
            });
        }
    }
}
