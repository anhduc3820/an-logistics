package vn.anlogistics.tms.shared.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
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

    /** Kết quả khi nhận một khoá. */
    public sealed interface Claim {}

    /** Khoá mới: xử lý yêu cầu như bình thường rồi gọi {@link #complete} hoặc {@link #release}. */
    public record Fresh() implements Claim {}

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
        var now = Instant.now(clock);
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
            return new Fresh();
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
    public void complete(UUID userId, UUID key, int status, @Nullable String jsonBody) {
        jdbc.sql("""
                        update shared.idempotency_keys
                        set response_status = :status, response_body = cast(:body as jsonb)
                        where user_id = :user and key = :key""")
                .param("status", status)
                .param("body", jsonBody)
                .param("user", userId)
                .param("key", key)
                .update();
    }

    /** Yêu cầu lỗi phía máy chủ: bỏ khoá để client gửi lại được. */
    @Transactional
    public void release(UUID userId, UUID key) {
        jdbc.sql("delete from shared.idempotency_keys where user_id = :user and key = :key")
                .param("user", userId)
                .param("key", key)
                .update();
    }
}
