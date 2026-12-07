package vn.anlogistics.tms.shared.infrastructure;

import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.ServerSideEncryption;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;
import vn.anlogistics.tms.shared.FileStorage;

/** Lưu tệp trên Amazon S3 (hoặc S3-compatible endpoint như MinIO) với mã hoá SSE-S3 AES256 (ADR-11, tab 7). */
final class S3FileStorage implements FileStorage {

    private final S3Client s3;
    private final S3Presigner presigner;
    private final StorageProperties.S3 config;
    private final Clock clock;

    S3FileStorage(S3Client s3, S3Presigner presigner, StorageProperties.S3 config, Clock clock) {
        this.s3 = s3;
        this.presigner = presigner;
        this.config = config;
        this.clock = clock;
    }

    @Override
    public PresignedUpload presignUpload(
            Bucket bucket, String key, String contentType, long contentLength, Duration ttl) {
        var putRequest = PutObjectRequest.builder()
                .bucket(bucketName(bucket))
                .key(key)
                .contentType(contentType)
                .contentLength(contentLength)
                .serverSideEncryption(ServerSideEncryption.AES256)
                .build();
        var presignRequest = PutObjectPresignRequest.builder()
                .signatureDuration(ttl)
                .putObjectRequest(putRequest)
                .build();
        var presigned = presigner.presignPutObject(presignRequest);
        // Host và Content-Length do trình duyệt tự đặt
        var headers = Map.of("Content-Type", contentType, "x-amz-server-side-encryption", "AES256");
        return new PresignedUpload(
                key, presigned.url().toString(), headers, clock.instant().plus(ttl));
    }

    @Override
    public PresignedDownload presignDownload(Bucket bucket, String key, Duration ttl) {
        var getRequest =
                GetObjectRequest.builder().bucket(bucketName(bucket)).key(key).build();
        var presignRequest = GetObjectPresignRequest.builder()
                .signatureDuration(ttl)
                .getObjectRequest(getRequest)
                .build();
        var presigned = presigner.presignGetObject(presignRequest);
        return new PresignedDownload(
                key, presigned.url().toString(), clock.instant().plus(ttl));
    }

    @Override
    public void putObject(Bucket bucket, String key, byte[] content, String contentType) {
        var request = PutObjectRequest.builder()
                .bucket(bucketName(bucket))
                .key(key)
                .contentType(contentType)
                .serverSideEncryption(ServerSideEncryption.AES256)
                .build();
        s3.putObject(request, RequestBody.fromBytes(content));
    }

    @Override
    public byte[] getObject(Bucket bucket, String key) {
        var request =
                GetObjectRequest.builder().bucket(bucketName(bucket)).key(key).build();
        return s3.getObjectAsBytes(request).asByteArray();
    }

    @Override
    public boolean exists(Bucket bucket, String key) {
        try {
            s3.headObject(HeadObjectRequest.builder()
                    .bucket(bucketName(bucket))
                    .key(key)
                    .build());
            return true;
        } catch (NoSuchKeyException ex) {
            return false;
        }
    }

    private String bucketName(Bucket bucket) {
        return switch (bucket) {
            case PROOFS -> config.bucketProofs();
            case DOCUMENTS -> config.bucketDocuments();
            case EXPORTS -> config.bucketExports();
        };
    }
}
