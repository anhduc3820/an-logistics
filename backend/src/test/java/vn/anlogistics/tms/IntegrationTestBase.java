package vn.anlogistics.tms;

import java.time.Duration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.lifecycle.Startables;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Lớp nền cho mọi kiểm thử tích hợp: PostGIS và Redis thật (tab 9 § Chiến lược kiểm thử), container chạy một lần cho
 * mọi lớp. Flyway chạy bằng {@code tms_owner}, ứng dụng bằng {@code tms_app}, để kiểm luôn quyền DB (tab 3). RustFS
 * (S3, Đ-30) chỉ khởi động khi kiểm thử gọi {@link #startS3()}, để container không dùng tới không làm hỏng mọi IT.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
public abstract class IntegrationTestBase {

    protected static final PostgreSQLContainer POSTGIS = new PostgreSQLContainer(
                    DockerImageName.parse("postgis/postgis:18-3.6").asCompatibleSubstituteFor("postgres"))
            .withInitScript("db/test-roles.sql");

    protected static final GenericContainer<?> REDIS =
            new GenericContainer<>(DockerImageName.parse("redis:8.12.0")).withExposedPorts(6379);

    protected static final GenericContainer<?> RUSTFS = new GenericContainer<>(
                    DockerImageName.parse("rustfs/rustfs:1.0.7"))
            .withEnv("RUSTFS_ACCESS_KEY", "test-access")
            .withEnv("RUSTFS_SECRET_KEY", "test-secret-key")
            .withExposedPorts(9000)
            .waitingFor(Wait.forListeningPort().withStartupTimeout(Duration.ofSeconds(60)));

    static {
        Startables.deepStart(POSTGIS, REDIS).join();
    }

    /** Kiểm thử cần S3 (từ P05: FileStorage) gọi trong {@code @BeforeAll} hoặc {@code @DynamicPropertySource}. */
    protected static synchronized String startS3() {
        if (!RUSTFS.isRunning()) {
            RUSTFS.start();
        }
        return "http://" + RUSTFS.getHost() + ":" + RUSTFS.getMappedPort(9000);
    }

    @DynamicPropertySource
    static void containerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGIS::getJdbcUrl);
        registry.add("spring.datasource.username", () -> "tms_app");
        registry.add("spring.datasource.password", () -> "app");
        // Mỗi cấu hình kiểm thử giữ một ngữ cảnh riêng; bể 20 kết nối của mỗi ngữ cảnh sẽ vượt giới hạn 100 của
        // PostgreSQL
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> 10);
        registry.add("spring.datasource.hikari.minimum-idle", () -> 1);
        registry.add("spring.flyway.user", () -> "tms_owner");
        registry.add("spring.flyway.password", () -> "owner");
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
    }
}
