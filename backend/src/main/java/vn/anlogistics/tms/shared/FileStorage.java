package vn.anlogistics.tms.shared;

import java.time.Duration;
import java.time.Instant;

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

    record PresignedUpload(String key, String url, Instant expiresAt) {}

    record PresignedDownload(String key, String url, Instant expiresAt) {}

    PresignedUpload presignUpload(Bucket bucket, String key, String contentType, long contentLength, Duration ttl);

    PresignedDownload presignDownload(Bucket bucket, String key, Duration ttl);

    void putObject(Bucket bucket, String key, byte[] content, String contentType);

    byte[] getObject(Bucket bucket, String key);

    boolean exists(Bucket bucket, String key);
}
