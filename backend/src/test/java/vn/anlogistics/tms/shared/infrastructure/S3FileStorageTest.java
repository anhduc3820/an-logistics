package vn.anlogistics.tms.shared.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.util.stream.Stream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import vn.anlogistics.tms.shared.FileStorage;
import vn.anlogistics.tms.shared.FileStorage.Bucket;
import vn.anlogistics.tms.shared.SlowStorageServer;
import vn.anlogistics.tms.shared.StorageUnavailableException;

/** Thời hạn của lời gọi kho tệp (TC-602-U1, ENG-602): S3 chậm không được giữ yêu cầu và kết nối DB quá lâu. */
class S3FileStorageTest {

    private static final Duration DELAY = Duration.ofSeconds(3);
    private static final byte[] CONTENT = {1, 2, 3};

    private interface Call {
        void on(FileStorage storage);
    }

    static Stream<Call> shortCalls() {
        return Stream.of(
                storage -> storage.headObject(Bucket.PROOFS, "a.jpg"),
                storage -> storage.getObject(Bucket.PROOFS, "a.jpg"),
                storage -> storage.putObject(Bucket.PROOFS, "a.jpg", CONTENT, "image/jpeg"),
                storage -> storage.deleteObject(Bucket.PROOFS, "a.jpg"),
                storage -> storage.headObject(Bucket.EXPORTS, "a.pdf"));
    }

    @ParameterizedTest
    @MethodSource("shortCalls")
    void slowStorageFailsWithinTheCallTimeout(Call call) {
        try (var server = new SlowStorageServer(DELAY, 200)) {
            var storage = storage(server, Duration.ofMillis(500), Duration.ofSeconds(30));
            assertUnavailableWithinDelay(() -> call.on(storage));
        }
    }

    @Test
    void largeFilesUseTheTransferTimeout() {
        try (var server = new SlowStorageServer(DELAY, 200)) {
            var storage = storage(server, Duration.ofSeconds(30), Duration.ofMillis(500));
            assertUnavailableWithinDelay(() -> storage.putObject(Bucket.EXPORTS, "a.pdf", CONTENT, "application/pdf"));
            assertUnavailableWithinDelay(() -> storage.getObject(Bucket.EXPORTS, "a.pdf"));
        }
        try (var server = new SlowStorageServer(Duration.ofSeconds(1), 200)) {
            var storage = storage(server, Duration.ofMillis(500), Duration.ofSeconds(30));
            assertThatCode(() -> storage.putObject(Bucket.EXPORTS, "a.pdf", CONTENT, "application/pdf"))
                    .doesNotThrowAnyException();
        }
    }

    @Test
    void failingStorageIsTriedTwice() {
        try (var server = new SlowStorageServer(Duration.ZERO, 503)) {
            var storage = storage(server, Duration.ofSeconds(10), Duration.ofSeconds(10));
            assertThatThrownBy(() -> storage.headObject(Bucket.PROOFS, "a.jpg"))
                    .isInstanceOf(StorageUnavailableException.class);
            assertThat(server.requests()).isEqualTo(2);
        }
    }

    private static void assertUnavailableWithinDelay(ThrowingCallable call) {
        long start = System.nanoTime();
        assertThatThrownBy(call).isInstanceOf(StorageUnavailableException.class);
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(DELAY);
    }

    private static FileStorage storage(SlowStorageServer server, Duration call, Duration transfer) {
        var limits = new StorageProperties.Limits(Duration.ofSeconds(2), call, transfer, 2);
        var s3 = new StorageProperties.S3(
                "ap-southeast-1", server.url(), "test", "test", true, "proofs", "documents", "exports", limits);
        return new StorageConfig().fileStorage(new StorageProperties("s3", "unused", s3), Clock.systemUTC());
    }
}
