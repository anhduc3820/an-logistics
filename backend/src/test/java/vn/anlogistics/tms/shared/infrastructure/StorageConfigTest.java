package vn.anlogistics.tms.shared.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import vn.anlogistics.tms.shared.FileStorage;
import vn.anlogistics.tms.shared.FileStorage.Bucket;

/** Nơi lưu tệp theo cấu hình (ENG-001): máy chủ AWS phải ghi lên S3, cấu hình sai thì dừng ngay lúc khởi động. */
class StorageConfigTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-22T01:00:00Z"), ZoneOffset.UTC);
    private static final String REGION = "ap-southeast-1";
    private static final String BUCKET = "ex-staging-proofs";

    /** application.yaml và application-aws.yaml thật; khoá truy cập giả thay cho vai trò máy. */
    private final ApplicationContextRunner aws = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(StorageConfig.class)
            .withBean(Clock.class, () -> CLOCK)
            .withSystemProperties("aws.accessKeyId=test", "aws.secretAccessKey=test")
            .withPropertyValues("spring.profiles.active=aws", "S3_REGION=" + REGION);

    @Test
    void awsProfileSignsUploadAndExportAddressesForTheProofsBucket() {
        aws.withPropertyValues("S3_BUCKET_PROOFS=" + BUCKET).run(context -> {
            assertThat(context).hasNotFailed();
            var storage = context.getBean(FileStorage.class);
            var ttl = Duration.ofMinutes(5);
            String host = "https://" + BUCKET + ".s3." + REGION + ".amazonaws.com/";

            assertThat(storage.presignUpload(Bucket.PROOFS, "a.jpg", "image/jpeg", 10, ttl)
                            .url())
                    .startsWith(host);
            assertThat(storage.presignDownload(Bucket.EXPORTS, "a.xlsx", ttl).url())
                    .startsWith(host);
        });
    }

    @Test
    void awsProfileKeepsTheTimeLimitsAndThePoolSize() {
        aws.withPropertyValues("S3_BUCKET_PROOFS=" + BUCKET).run(context -> {
            assertThat(context.getBean(StorageProperties.class).s3().limits())
                    .isEqualTo(new StorageProperties.Limits(
                            Duration.ofSeconds(2), Duration.ofSeconds(10), Duration.ofSeconds(60), 2));
            var environment = context.getEnvironment();
            assertThat(environment.getProperty("spring.datasource.hikari.maximum-pool-size"))
                    .isEqualTo("20");
            assertThat(environment.getProperty("spring.datasource.hikari.connection-timeout"))
                    .isEqualTo("5000");
        });
    }

    @Test
    void awsProfileDoesNotStartWithoutTheProofsBucket() {
        aws.run(context -> assertThat(context)
                .getFailure()
                .rootCause()
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("tms.storage.s3.bucket-proofs"));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "S4"})
    void unknownModeIsRefused(String mode) {
        assertRefused(mode, REGION, BUCKET, BUCKET, "tms.storage.mode");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {" ", "${S3_VALUE}"})
    void s3ModeRefusesBlankOrUnresolvedValues(String value) {
        assertRefused("s3", value, BUCKET, BUCKET, "tms.storage.s3.region");
        assertRefused("s3", REGION, value, BUCKET, "tms.storage.s3.bucket-proofs");
        assertRefused("s3", REGION, BUCKET, value, "tms.storage.s3.bucket-exports");
    }

    @Test
    void localModeNeedsNoS3Settings() {
        assertThat(storage("local", "", "", "")).isInstanceOf(LocalFileStorage.class);
    }

    private static void assertRefused(String mode, String region, String proofs, String exports, String key) {
        assertThatThrownBy(() -> storage(mode, region, proofs, exports))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(key);
    }

    private static FileStorage storage(String mode, String region, String proofs, String exports) {
        var limits =
                new StorageProperties.Limits(Duration.ofSeconds(2), Duration.ofSeconds(10), Duration.ofSeconds(60), 2);
        var s3 = new StorageProperties.S3(region, null, null, null, false, proofs, "documents", exports, limits);
        return new StorageConfig().fileStorage(new StorageProperties(mode, "target/storage-test", s3), CLOCK);
    }
}
