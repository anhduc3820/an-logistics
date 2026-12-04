package vn.anlogistics.tms.shared.infrastructure;

import java.net.URI;
import java.nio.file.Path;
import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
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
            var region = Region.of(s3Props.region());
            var s3Builder = S3Client.builder().region(region);
            var presignerBuilder = S3Presigner.builder().region(region);
            if (s3Props.endpoint() != null && !s3Props.endpoint().isBlank()) {
                var uri = URI.create(s3Props.endpoint().trim());
                s3Builder
                        .endpointOverride(uri)
                        .serviceConfiguration(S3Configuration.builder()
                                .pathStyleAccessEnabled(true)
                                .build());
                presignerBuilder.endpointOverride(uri);
            }
            return new S3FileStorage(s3Builder.build(), presignerBuilder.build(), s3Props, clock);
        }
        return new LocalFileStorage(Path.of(properties.localDir()), clock);
    }
}
