package vn.anlogistics.tms;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/** PostGIS và Redis thật cho kiểm thử tích hợp (tab 9 § Chiến lược kiểm thử). */
@TestConfiguration(proxyBeanMethods = false)
class TestcontainersConfiguration {

    static final DockerImageName POSTGIS =
            DockerImageName.parse("postgis/postgis:18-3.6").asCompatibleSubstituteFor("postgres");
    static final DockerImageName REDIS = DockerImageName.parse("redis:8.12.0");

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer(POSTGIS);
    }

    @Bean
    @ServiceConnection(name = "redis")
    GenericContainer<?> redis() {
        return new GenericContainer<>(REDIS).withExposedPorts(6379);
    }
}
