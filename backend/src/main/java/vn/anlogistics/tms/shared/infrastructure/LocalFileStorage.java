package vn.anlogistics.tms.shared.infrastructure;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.FileStorage;

/**
 * Lưu tệp vào thư mục cục bộ cho môi trường phát triển và kiểm thử không có S3/RustFS. Không dùng cho triển khai thật
 * (tab 1 § 6: máy chủ không giữ trạng thái cục bộ).
 */
final class LocalFileStorage implements FileStorage {

    private final Path rootDir;
    private final Clock clock;

    LocalFileStorage(Path rootDir, Clock clock) {
        this.rootDir = rootDir.toAbsolutePath().normalize();
        this.clock = clock;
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
        resolve(bucket, key);
        var expiresAt = clock.instant().plus(ttl);
        var headers = new LinkedHashMap<String, String>();
        headers.put("Content-Type", contentType);
        if (sha256Base64 != null && !sha256Base64.isBlank()) {
            headers.put("x-amz-checksum-sha256", sha256Base64);
        }
        return new PresignedUpload(
                key,
                "local://upload/" + bucket.name().toLowerCase(Locale.ROOT) + "/" + key,
                Map.copyOf(headers),
                expiresAt);
    }

    @Override
    public PresignedDownload presignDownload(Bucket bucket, String key, Duration ttl) {
        resolve(bucket, key);
        var expiresAt = clock.instant().plus(ttl);
        return new PresignedDownload(
                key, "local://download/" + bucket.name().toLowerCase(Locale.ROOT) + "/" + key, expiresAt);
    }

    @Override
    public void putObject(Bucket bucket, String key, byte[] content, String contentType) {
        var target = resolve(bucket, key);
        try {
            var parent = target.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.write(target, content);
        } catch (IOException ex) {
            throw new UncheckedIOException("Không ghi được tệp vào thư mục cục bộ", ex);
        }
    }

    @Override
    public byte[] getObject(Bucket bucket, String key) {
        var target = resolve(bucket, key);
        try {
            return Files.readAllBytes(target);
        } catch (IOException ex) {
            throw new UncheckedIOException("Không đọc được tệp từ thư mục cục bộ", ex);
        }
    }

    @Override
    public void deleteObject(Bucket bucket, String key) {
        try {
            Files.deleteIfExists(resolve(bucket, key));
        } catch (IOException ex) {
            throw new UncheckedIOException("Không xoá được tệp trong thư mục cục bộ", ex);
        }
    }

    @Override
    public boolean exists(Bucket bucket, String key) {
        return Files.isRegularFile(resolve(bucket, key));
    }

    @Override
    public Optional<ObjectMetadata> headObject(Bucket bucket, String key) {
        var target = resolve(bucket, key);
        if (!Files.isRegularFile(target)) {
            return Optional.empty();
        }
        try {
            long size = Files.size(target);
            String contentType = Files.probeContentType(target);
            return Optional.of(new ObjectMetadata(size, contentType, null));
        } catch (IOException ex) {
            throw new UncheckedIOException("Không đọc được thông tin tệp cục bộ", ex);
        }
    }

    private Path resolve(Bucket bucket, String key) {
        var bucketDir = rootDir.resolve(bucket.name().toLowerCase(Locale.ROOT)).normalize();
        var resolved = bucketDir.resolve(key).normalize();
        if (!resolved.startsWith(bucketDir)) {
            throw new IllegalArgumentException("Khoá tệp không hợp lệ");
        }
        return resolved;
    }
}
