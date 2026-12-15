package vn.anlogistics.tms.shared;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Giao diện lưu trữ tệp (ảnh bằng chứng, giấy tờ xe/tài xế, file xuất Excel/PDF) theo ADR-11. Bản thật ghi lên S3
 * (SSE-S3, presigned URL); bản cục bộ/kiểm thử ghi vào thư mục tạm.
 */
public interface FileStorage {

    enum Bucket {
        PROOFS,
        DOCUMENTS,
        EXPORTS
    }

    /** {@code headers}: header trình duyệt phải gửi kèm lệnh PUT, vì chúng nằm trong chữ ký. */
    record PresignedUpload(String key, String url, Map<String, String> headers, Instant expiresAt) {}

    record PresignedDownload(String key, String url, Instant expiresAt) {}

    record ObjectMetadata(
            long contentLength,
            @Nullable String contentType,
            @Nullable String sha256Base64) {}

    PresignedUpload presignUpload(Bucket bucket, String key, String contentType, long contentLength, Duration ttl);

    default PresignedUpload presignUpload(
            Bucket bucket,
            String key,
            String contentType,
            long contentLength,
            @Nullable String sha256Base64,
            Duration ttl) {
        return presignUpload(bucket, key, contentType, contentLength, ttl);
    }

    PresignedDownload presignDownload(Bucket bucket, String key, Duration ttl);

    void putObject(Bucket bucket, String key, byte[] content, String contentType);

    byte[] getObject(Bucket bucket, String key);

    boolean exists(Bucket bucket, String key);

    /** Xoá một đối tượng (việc dọn ảnh quá hạn, Đ-51); đối tượng không có thì coi như đã xoá, không lỗi. */
    void deleteObject(Bucket bucket, String key);

    Optional<ObjectMetadata> headObject(Bucket bucket, String key);
}
