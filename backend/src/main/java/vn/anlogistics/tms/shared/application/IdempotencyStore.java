package vn.anlogistics.tms.shared.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Bảng {@code shared.idempotency_keys} (Đ-05): giữ phản hồi của POST tạo mới theo (người, khoá) trong 24 giờ (tab 4 §
 * Quy ước API). Mỗi bước một giao dịch ngắn, tách khỏi giao dịch của use case.
 */
@Component
public class IdempotencyStore {

    static final Duration RETENTION = Duration.ofHours(24);

    /** Khoá chưa có phản hồi quá lâu là của yêu cầu đã chết theo máy chủ; phải dài hơn yêu cầu lâu nhất (Đ-72). */
    static final Duration STALE_CLAIM = Duration.ofMinutes(5);

    /** Kết quả khi nhận một khoá. */
    public sealed interface Claim {}

    /**
     * Khoá mới, hoặc khoá lấy lại của yêu cầu đã chết: xử lý như bình thường rồi gọi {@link #complete} hoặc
     * {@link #release} với đúng {@code claimedAt}, để yêu cầu cũ chạy chậm không ghi đè lên yêu cầu lấy lại khoá.
     */
    public record Fresh(Instant claimedAt) implements Claim {}

    /** Đã xử lý xong với cùng thân yêu cầu: trả lại đúng phản hồi cũ. */
    public record Replay(int status, @Nullable String body) implements Claim {}

    /** Cùng khoá nhưng khác thân yêu cầu, hoặc yêu cầu trước còn đang chạy: 409 DUPLICATE. */
    public record Conflict() implements Claim {}

    private final JdbcClient jdbc;
    private final Clock clock;

    IdempotencyStore(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Transactional
    public Claim claim(UUID userId, UUID key, UUID companyId, String method, String path, String requestHash) {
        // PostgreSQL giữ tới micro giây: cắt trước để so sánh bằng khi hoàn tất
        var now = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
        jdbc.sql("delete from shared.idempotency_keys where user_id = :user and key = :key and created_at < :expired")
                .param("user", userId)
                .param("key", key)
                .param("expired", java.sql.Timestamp.from(now.minus(RETENTION)))
                .update();
        int inserted = jdbc.sql("""
                        insert into shared.idempotency_keys
                          (user_id, key, company_id, request_method, request_path, request_hash, created_at)
                        values (:user, :key, :company, :method, :path, :hash, :now)
                        on conflict (user_id, key) do nothing""")
                .param("user", userId)
                .param("key", key)
                .param("company", companyId)
                .param("method", method)
                .param("path", path)
                .param("hash", requestHash)
                .param("now", java.sql.Timestamp.from(now))
                .update();
        if (inserted == 1) {
            return new Fresh(now);
        }
        int takenOver = jdbc.sql("""
                        update shared.idempotency_keys set created_at = :now
                        where user_id = :user and key = :key and request_hash = :hash
                          and response_status is null and created_at < :stale""")
                .param("now", java.sql.Timestamp.from(now))
                .param("user", userId)
                .param("key", key)
                .param("hash", requestHash)
                .param("stale", java.sql.Timestamp.from(now.minus(STALE_CLAIM)))
                .update();
        if (takenOver == 1) {
            return new Fresh(now);
        }
        return jdbc.sql("""
                        select request_hash, response_status, response_body::text as body
                        from shared.idempotency_keys where user_id = :user and key = :key""")
                .param("user", userId)
                .param("key", key)
                .query((rs, row) -> {
                    var status = rs.getObject("response_status", Integer.class);
                    if (!requestHash.equals(rs.getString("request_hash")) || status == null) {
                        return (Claim) new Conflict();
                    }
                    return new Replay(status, rs.getString("body"));
                })
                .single();
    }

    @Transactional
    public void complete(UUID userId, UUID key, Instant claimedAt, int status, @Nullable String jsonBody) {
        jdbc.sql("""
                        update shared.idempotency_keys
                        set response_status = :status, response_body = cast(:body as jsonb)
                        where user_id = :user and key = :key and created_at = :claimedAt""")
                .param("claimedAt", java.sql.Timestamp.from(claimedAt))
                .param("status", status)
                .param("body", jsonBody)
                .param("user", userId)
                .param("key", key)
                .update();
    }

    /** Yêu cầu lỗi phía máy chủ: bỏ khoá để client gửi lại được. */
    @Transactional
    public void release(UUID userId, UUID key, Instant claimedAt) {
        jdbc.sql("delete from shared.idempotency_keys where user_id = :user and key = :key and created_at = :claimedAt")
                .param("claimedAt", java.sql.Timestamp.from(claimedAt))
                .param("user", userId)
                .param("key", key)
                .update();
    }
}
