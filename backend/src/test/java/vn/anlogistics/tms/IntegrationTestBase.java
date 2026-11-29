package vn.anlogistics.tms;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.lifecycle.Startables;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Lớp nền cho mọi kiểm thử tích hợp: PostGIS, Redis, RustFS thật (tab 9 § Chiến lược kiểm thử; Đ-30), container chạy
 * một lần cho mọi lớp. Flyway chạy bằng {@code tms_owner}, ứng dụng bằng {@code tms_app}, để kiểm luôn quyền DB (tab 3).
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
            .withExposedPorts(9000);

    static {
        Startables.deepStart(POSTGIS, REDIS, RUSTFS).join();
    }

    @DynamicPropertySource
    static void containerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGIS::getJdbcUrl);
        registry.add("spring.datasource.username", () -> "tms_app");
        registry.add("spring.datasource.password", () -> "app");
        registry.add("spring.flyway.user", () -> "tms_owner");
        registry.add("spring.flyway.password", () -> "owner");
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("tms.storage.s3.endpoint", () -> "http://" + RUSTFS.getHost() + ":" + RUSTFS.getMappedPort(9000));
    }
}
