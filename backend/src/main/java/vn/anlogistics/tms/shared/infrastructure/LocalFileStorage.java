package vn.anlogistics.tms.shared.infrastructure;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import vn.anlogistics.tms.shared.FileStorage;

/**
 * Lưu tệp vào thư mục cục bộ cho môi trường phát triển và kiểm thử không có S3/MinIO. Không dùng cho triển khai thật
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
        resolve(bucket, key);
        var expiresAt = clock.instant().plus(ttl);
        return new PresignedUpload(
                key,
                "local://upload/" + bucket.name().toLowerCase(Locale.ROOT) + "/" + key,
                Map.of("Content-Type", contentType),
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
    public boolean exists(Bucket bucket, String key) {
        return Files.isRegularFile(resolve(bucket, key));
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
