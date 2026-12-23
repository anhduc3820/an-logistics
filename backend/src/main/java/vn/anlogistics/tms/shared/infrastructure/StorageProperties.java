package vn.anlogistics.tms.shared.infrastructure;

import java.time.Duration;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "tms.storage")
public record StorageProperties(String mode, String localDir, S3 s3) {

    public record S3(
            String region,
            @Nullable String endpoint,
            @Nullable String accessKey,
            @Nullable String secretKey,
            @Nullable Boolean pathStyleAccess,
            String bucketProofs,
            String bucketDocuments,
            String bucketExports,
            Limits limits) {}

    /**
     * Thời hạn gọi S3 (ENG-602).
     *
     * @param callTimeout cả lời gọi, gồm các lần thử lại: hỏi thông tin, xoá, đọc và ghi ảnh bằng chứng (tối đa 2 MB)
     * @param transferTimeout cả lời gọi: đọc và ghi tệp ở các bucket khác
     */
    public record Limits(Duration connectTimeout, Duration callTimeout, Duration transferTimeout, int maxAttempts) {}
}
