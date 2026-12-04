package vn.anlogistics.tms.shared.infrastructure;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "tms.storage")
public record StorageProperties(String mode, String localDir, S3 s3) {

    public record S3(
            String region, String endpoint, String bucketProofs, String bucketDocuments, String bucketExports) {}
}
