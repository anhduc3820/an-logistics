package vn.anlogistics.tms.shared.infrastructure;

import java.time.Clock;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.exception.SdkServiceException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.ChecksumMode;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.ServerSideEncryption;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;
import vn.anlogistics.tms.shared.FileStorage;
import vn.anlogistics.tms.shared.StorageUnavailableException;

/** Lưu tệp trên Amazon S3 (hoặc S3-compatible endpoint như RustFS) với mã hoá SSE-S3 AES256 (ADR-11, tab 7, Đ-30). */
final class S3FileStorage implements FileStorage {

    private final S3Client s3;
    private final S3Presigner presigner;
    private final StorageProperties.S3 config;
    private final Clock clock;
    private final boolean useServerSideEncryption;

    S3FileStorage(S3Client s3, S3Presigner presigner, StorageProperties.S3 config, Clock clock) {
        this.s3 = s3;
        this.presigner = presigner;
        this.config = config;
        this.clock = clock;
        this.useServerSideEncryption =
                config.endpoint() == null || config.endpoint().isBlank();
    }

    @Override
    public PresignedUpload presignUpload(
            Bucket bucket, String key, String contentType, long contentLength, Duration ttl) {
        return presignUpload(bucket, key, contentType, contentLength, null, ttl);
    }

    @Override
    public PresignedUpload presignUpload(
            Bucket bucket,
            String key,
            String contentType,
            long contentLength,
            @Nullable String sha256Base64,
            Duration ttl) {
        var putBuilder = PutObjectRequest.builder()
                .bucket(bucketName(bucket))
                .key(key)
                .contentType(contentType)
                .contentLength(contentLength);
        var headers = new LinkedHashMap<String, String>();
        headers.put("Content-Type", contentType);
        if (useServerSideEncryption) {
            putBuilder.serverSideEncryption(ServerSideEncryption.AES256);
            headers.put("x-amz-server-side-encryption", "AES256");
        }
        if (sha256Base64 != null && !sha256Base64.isBlank()) {
            putBuilder.checksumSHA256(sha256Base64);
            headers.put("x-amz-checksum-sha256", sha256Base64);
        }
        var presignRequest = PutObjectPresignRequest.builder()
                .signatureDuration(ttl)
                .putObjectRequest(putBuilder.build())
                .build();
        var presigned = presigner.presignPutObject(presignRequest);
        return new PresignedUpload(
                key,
                presigned.url().toString(),
                Map.copyOf(headers),
                clock.instant().plus(ttl));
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
        var builder =
                PutObjectRequest.builder().bucket(bucketName(bucket)).key(key).contentType(contentType);
        builder.overrideConfiguration(override -> override.apiCallTimeout(contentTimeout(bucket)));
        if (useServerSideEncryption) {
            builder.serverSideEncryption(ServerSideEncryption.AES256);
        }
        call(() -> s3.putObject(builder.build(), RequestBody.fromBytes(content)));
    }

    @Override
    public byte[] getObject(Bucket bucket, String key) {
        var request = GetObjectRequest.builder()
                .bucket(bucketName(bucket))
                .key(key)
                .overrideConfiguration(override -> override.apiCallTimeout(contentTimeout(bucket)))
                .build();
        return call(() -> s3.getObjectAsBytes(request).asByteArray());
    }

    @Override
    public void deleteObject(Bucket bucket, String key) {
        call(() -> s3.deleteObject(DeleteObjectRequest.builder()
                .bucket(bucketName(bucket))
                .key(key)
                .build()));
    }

    @Override
    public boolean exists(Bucket bucket, String key) {
        return headObject(bucket, key).isPresent();
    }

    @Override
    public Optional<ObjectMetadata> headObject(Bucket bucket, String key) {
        try {
            var response = call(() -> s3.headObject(HeadObjectRequest.builder()
                    .bucket(bucketName(bucket))
                    .key(key)
                    .checksumMode(ChecksumMode.ENABLED)
                    .build()));
            long length = response.contentLength() != null ? response.contentLength() : 0L;
            return Optional.of(new ObjectMetadata(length, response.contentType(), response.checksumSHA256()));
        } catch (NoSuchKeyException ex) {
            return Optional.empty();
        }
    }

    /** Lỗi mà gửi lại sau có thể hết thì đổi thành {@link StorageUnavailableException}; lỗi khác giữ nguyên. */
    private static <T> T call(Supplier<T> request) {
        try {
            return request.get();
        } catch (SdkServiceException ex) {
            if (isUnavailable(ex.statusCode())) {
                throw new StorageUnavailableException(ex);
            }
            throw ex;
        } catch (SdkException ex) {
            // không có phản hồi: mất kết nối, quá thời hạn
            throw new StorageUnavailableException(ex);
        }
    }

    /** 401 và 403 là quyền của máy chủ, không phải lỗi của ảnh: từ chối sự kiện sẽ làm mất việc của tài xế. */
    private static boolean isUnavailable(int status) {
        return status >= 500 || status == 401 || status == 403 || status == 408 || status == 429;
    }

    /** Ảnh bằng chứng tối đa 2 MB và được đọc trong giao dịch của sự kiện tài xế, nên theo thời hạn ngắn. */
    private Duration contentTimeout(Bucket bucket) {
        var limits = config.limits();
        return bucket == Bucket.PROOFS ? limits.callTimeout() : limits.transferTimeout();
    }

    private String bucketName(Bucket bucket) {
        return switch (bucket) {
            case PROOFS -> config.bucketProofs();
            case DOCUMENTS -> config.bucketDocuments();
            case EXPORTS -> config.bucketExports();
        };
    }
}
