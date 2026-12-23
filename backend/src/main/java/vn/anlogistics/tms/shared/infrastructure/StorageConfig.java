package vn.anlogistics.tms.shared.infrastructure;

import java.net.URI;
import java.nio.file.Path;
import java.time.Clock;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.http.apache5.Apache5HttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import vn.anlogistics.tms.shared.FileStorage;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(StorageProperties.class)
class StorageConfig {

    @Bean
    FileStorage fileStorage(StorageProperties properties, Clock clock) {
        if ("s3".equalsIgnoreCase(properties.mode())) {
            var s3Props = properties.s3();
            requireValue("region", s3Props.region());
            requireValue("bucket-proofs", s3Props.bucketProofs());
            requireValue("bucket-exports", s3Props.bucketExports());
            var region = Region.of(s3Props.region());
            var limits = s3Props.limits();
            var s3Builder = S3Client.builder()
                    .region(region)
                    .httpClientBuilder(Apache5HttpClient.builder().connectionTimeout(limits.connectTimeout()))
                    .overrideConfiguration(override -> override.apiCallTimeout(limits.callTimeout())
                            .retryStrategy(retry -> retry.maxAttempts(limits.maxAttempts())));
            var presignerBuilder = S3Presigner.builder().region(region);
            boolean hasCustomEndpoint =
                    s3Props.endpoint() != null && !s3Props.endpoint().isBlank();
            boolean pathStyle = hasCustomEndpoint || Boolean.TRUE.equals(s3Props.pathStyleAccess());
            if (pathStyle) {
                var s3Config =
                        S3Configuration.builder().pathStyleAccessEnabled(true).build();
                s3Builder.serviceConfiguration(s3Config);
                presignerBuilder.serviceConfiguration(s3Config);
            }
            if (hasCustomEndpoint) {
                var uri = URI.create(s3Props.endpoint().trim());
                s3Builder.endpointOverride(uri);
                presignerBuilder.endpointOverride(uri);
            }
            if (s3Props.accessKey() != null
                    && !s3Props.accessKey().isBlank()
                    && s3Props.secretKey() != null
                    && !s3Props.secretKey().isBlank()) {
                var creds = StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(s3Props.accessKey(), s3Props.secretKey()));
                s3Builder.credentialsProvider(creds);
                presignerBuilder.credentialsProvider(creds);
            }
            return new S3FileStorage(s3Builder.build(), presignerBuilder.build(), s3Props, clock);
        }
        if ("local".equalsIgnoreCase(properties.mode())) {
            return new LocalFileStorage(Path.of(properties.localDir()), clock);
        }
        throw new IllegalStateException("tms.storage.mode chỉ nhận s3 hoặc local, đang là: " + properties.mode());
    }

    /** Biến môi trường bị thiếu không làm Spring dừng: chuỗi {@code ${TÊN_BIẾN}} được giữ nguyên trong thuộc tính. */
    private static void requireValue(String name, @Nullable String value) {
        if (value == null || value.isBlank() || value.contains("${")) {
            throw new IllegalStateException("Lưu tệp trên S3 cần giá trị cho tms.storage.s3." + name);
        }
    }
}
