package vn.anlogistics.tms;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

/**
 * Cấu hình của máy chủ AWS (profile {@code aws}, tab 8): mọi giá trị riêng của môi trường đến từ biến môi trường
 * do {@code deploy.sh} sinh từ SSM, quyền S3 đến từ vai trò máy, không có khoá nào viết trong file.
 */
class AwsProfileConfigTest {

    private final Map<String, String> aws = load("application-aws.yaml");

    @Test
    void awsProfileHasNoLiteralSecrets() {
        assertThat(aws).isNotEmpty();
        aws.forEach((key, value) -> {
            String name = key.toLowerCase(Locale.ROOT);
            if (name.contains("password") || name.contains("secret") || name.contains("key")) {
                assertThat(value).as(key).matches("\\$\\{[A-Z0-9_]+}");
            }
        });
    }

    @Test
    void awsProfileUsesTheInstanceRoleForS3() {
        assertThat(aws)
                .containsEntry("tms.storage.s3.region", "${S3_REGION}")
                .containsEntry("tms.storage.s3.bucket-proofs", "${S3_BUCKET_PROOFS}")
                .containsEntry("tms.storage.s3.bucket-exports", "${S3_BUCKET_PROOFS}")
                .containsEntry("tms.storage.s3.path-style-access", "false")
                .doesNotContainKeys(
                        "tms.storage.s3.endpoint", "tms.storage.s3.access-key", "tms.storage.s3.secret-key");
    }

    @Test
    void awsProfileStoresFilesInS3AndTakesEveryBucketFromTheEnvironment() {
        assertThat(aws).containsEntry("tms.storage.mode", "s3");
        assertThat(aws.keySet())
                .filteredOn(key -> key.startsWith("tms.storage.s3.bucket-"))
                .isNotEmpty()
                .allSatisfy(key -> assertThat(aws.get(key)).as(key).matches("\\$\\{[A-Z0-9_]+}"));
    }

    @Test
    void awsProfileReadsDatabaseAndRedisFromTheEnvironment() {
        assertThat(aws)
                .containsEntry("spring.datasource.url", "${DB_URL}")
                .containsEntry("spring.datasource.username", "${DB_APP_USER}")
                .containsEntry("spring.datasource.password", "${DB_APP_PASSWORD}")
                .containsEntry("spring.flyway.user", "${DB_OWNER_USER}")
                .containsEntry("spring.flyway.password", "${DB_OWNER_PASSWORD}")
                .containsEntry("spring.data.redis.url", "${REDIS_URL}");
    }

    @Test
    void onlyTheAwsProfilePublishesMetricsToCloudWatch() {
        assertThat(aws)
                .containsEntry("tms.metrics.cloudwatch.enabled", "true")
                .containsEntry("tms.metrics.cloudwatch.namespace", "TMS/App")
                .containsEntry("tms.metrics.cloudwatch.region", "${S3_REGION}");
        assertThat(load("application.yaml")).containsEntry("tms.metrics.cloudwatch.enabled", "false");
    }

    @Test
    void awsProfileTrustsTheHeadersSetByCaddy() {
        assertThat(aws).containsEntry("server.forward-headers-strategy", "framework");
    }

    @Test
    void awsProfileDoesNotWidenTheActuatorExposure() {
        assertThat(load("application.yaml")).containsEntry("management.endpoints.web.exposure.include", "health");
        assertThat(aws.keySet()).noneMatch(key -> key.startsWith("management.endpoints"));
    }

    private static Map<String, String> load(String resource) {
        try {
            Map<String, String> properties = new LinkedHashMap<>();
            for (PropertySource<?> source :
                    new YamlPropertySourceLoader().load(resource, new ClassPathResource(resource))) {
                EnumerablePropertySource<?> enumerable = (EnumerablePropertySource<?>) source;
                for (String name : enumerable.getPropertyNames()) {
                    properties.put(name, String.valueOf(enumerable.getProperty(name)));
                }
            }
            return properties;
        } catch (IOException e) {
            throw new IllegalStateException("Không đọc được " + resource, e);
        }
    }
}
