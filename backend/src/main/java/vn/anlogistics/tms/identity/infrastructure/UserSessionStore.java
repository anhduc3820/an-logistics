package vn.anlogistics.tms.identity.infrastructure;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.identity.domain.ClientType;

/**
 * Lưu và thu hồi phiên theo thiết bị ở {@code identity.user_sessions} và {@code shared.spring_session} (Đ-13). Bảng chỉ
 * giữ SHA-256 của mã phiên, vì mã phiên mở được phiên đang dùng (Đ-72).
 */
@Component
public class UserSessionStore {

    public record UserSessionRow(
            String sessionHash,
            UUID userId,
            ClientType client,
            @Nullable UUID deviceId,
            @Nullable String deviceName,
            @Nullable String ip,
            @Nullable String userAgent,
            Instant createdAt,
            Instant lastSeenAt,
            @Nullable Instant revokedAt,
            @Nullable UUID revokedBy) {}

    private final JdbcClient jdbc;
    private final Clock clock;

    public UserSessionStore(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public void record(
            String sessionPrimaryId,
            UUID companyId,
            UUID userId,
            ClientType client,
            @Nullable UUID deviceId,
            @Nullable String deviceName,
            @Nullable String ip,
            @Nullable String userAgent) {
        var now = Timestamp.from(clock.instant());
        jdbc.sql("""
                        insert into identity.user_sessions
                            (session_hash, company_id, user_id, client, device_id, device_name, ip, user_agent,
                             created_at, last_seen_at)
                        values (:id, :companyId, :userId, :client, :deviceId, :deviceName, cast(:ip as inet),
                                :userAgent, :now, :now)
                        on conflict (session_hash) do update
                        set last_seen_at = excluded.last_seen_at,
                            ip = excluded.ip,
                            user_agent = excluded.user_agent""")
                .param("id", hash(sessionPrimaryId))
                .param("companyId", companyId)
                .param("userId", userId)
                .param("client", client.name())
                .param("deviceId", deviceId)
                .param("deviceName", deviceName)
                .param("ip", ip)
                .param("userAgent", userAgent)
                .param("now", now)
                .update();
    }

    public boolean isRevoked(String sessionPrimaryId) {
        return jdbc.sql("select revoked_at is not null from identity.user_sessions where session_hash = :id")
                .param("id", hash(sessionPrimaryId))
                .query(Boolean.class)
                .optional()
                .orElse(false);
    }

    /** Trạng thái phải kiểm ở mỗi yêu cầu của người đã đăng nhập. */
    public record SessionState(boolean revoked, boolean mustChangePassword) {}

    /** Một câu lệnh cho cả hai điều; phiên không có dòng trong {@code user_sessions} vẫn phải theo cờ của tài khoản. */
    public SessionState stateOf(UUID userId, @Nullable String sessionPrimaryId) {
        return jdbc.sql("""
                        select u.must_change_password,
                               exists (select 1 from identity.user_sessions s
                                       where s.session_hash = :sessionId and s.revoked_at is not null) as revoked
                        from identity.users u
                        where u.id = :userId""")
                .param("sessionId", sessionPrimaryId == null ? "" : hash(sessionPrimaryId))
                .param("userId", userId)
                .query((rs, rowNum) ->
                        new SessionState(rs.getBoolean("revoked"), rs.getBoolean("must_change_password")))
                .optional()
                .orElse(new SessionState(true, true));
    }

    /** Cập nhật {@code last_seen_at} tối đa một lần mỗi {@code minInterval} (Đ-13). */
    public void touchIfStale(String sessionPrimaryId, Instant threshold) {
        jdbc.sql("""
                        update identity.user_sessions
                        set last_seen_at = :now
                        where session_hash = :id
                          and revoked_at is null
                          and last_seen_at < :threshold""")
                .param("now", Timestamp.from(clock.instant()))
                .param("id", hash(sessionPrimaryId))
                .param("threshold", Timestamp.from(threshold))
                .update();
    }

    public List<UserSessionRow> listByUser(UUID companyId, UUID userId) {
        return jdbc.sql("""
                        select session_hash, user_id, client, device_id, device_name,
                               host(ip) as ip, user_agent, created_at, last_seen_at, revoked_at, revoked_by
                        from identity.user_sessions
                        where company_id = :companyId and user_id = :userId
                        order by created_at desc""")
                .param("companyId", companyId)
                .param("userId", userId)
                .query((rs, rowNum) -> new UserSessionRow(
                        rs.getString("session_hash"),
                        rs.getObject("user_id", UUID.class),
                        ClientType.valueOf(rs.getString("client")),
                        rs.getObject("device_id", UUID.class),
                        rs.getString("device_name"),
                        rs.getString("ip"),
                        rs.getString("user_agent"),
                        rs.getTimestamp("created_at").toInstant(),
                        rs.getTimestamp("last_seen_at").toInstant(),
                        Optional.ofNullable(rs.getTimestamp("revoked_at"))
                                .map(Timestamp::toInstant)
                                .orElse(null),
                        rs.getObject("revoked_by", UUID.class)))
                .list();
    }

    public int revokeAllForUser(UUID companyId, UUID userId, @Nullable UUID revokedBy) {
        return revokeExcept(companyId, userId, "", revokedBy);
    }

    /** Thu hồi mọi phiên của người dùng, trừ phiên đang dùng. */
    public int revokeOthersForUser(UUID companyId, UUID userId, String currentSessionId) {
        return revokeExcept(companyId, userId, currentSessionId, userId);
    }

    private int revokeExcept(UUID companyId, UUID userId, String keptSessionId, @Nullable UUID revokedBy) {
        var now = Timestamp.from(clock.instant());
        var ids = jdbc.sql("""
                        update identity.user_sessions
                        set revoked_at = :now, revoked_by = :revokedBy
                        where company_id = :companyId and user_id = :userId and revoked_at is null
                          and session_hash <> :kept
                        returning session_hash""")
                .param("now", now)
                .param("revokedBy", revokedBy)
                .param("companyId", companyId)
                .param("userId", userId)
                .param("kept", keptSessionId.isEmpty() ? "" : hash(keptSessionId))
                .query(String.class)
                .list();
        if (!ids.isEmpty()) {
            deleteSpringSessions(ids);
        }
        return ids.size();
    }

    /** @param sessionHash giá trị {@link UserSessionRow#sessionHash()} */
    public boolean revokeSingle(UUID companyId, UUID userId, String sessionHash, @Nullable UUID revokedBy) {
        var updated = jdbc.sql("""
                        update identity.user_sessions
                        set revoked_at = :now, revoked_by = :revokedBy
                        where company_id = :companyId
                          and user_id = :userId
                          and session_hash = :hash
                          and revoked_at is null""")
                .param("now", Timestamp.from(clock.instant()))
                .param("revokedBy", revokedBy)
                .param("companyId", companyId)
                .param("userId", userId)
                .param("hash", sessionHash)
                .update();
        if (updated > 0) {
            deleteSpringSessions(List.of(sessionHash));
        }
        return updated > 0;
    }

    private void deleteSpringSessions(List<String> hashes) {
        jdbc.sql("""
                        delete from shared.spring_session
                        where encode(sha256(convert_to(session_id::text, 'UTF8')), 'hex') in (:hashes)""").param("hashes", hashes).update();
    }

    /** SHA-256 dạng hex thường, cùng kết quả với {@code encode(sha256(…), 'hex')} của PostgreSQL. */
    static String hash(String sessionId) {
        try {
            var digest = MessageDigest.getInstance("SHA-256").digest(sessionId.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    public void markLoggedOut(String sessionPrimaryId, @Nullable UUID actorUserId) {
        jdbc.sql("""
                        update identity.user_sessions
                        set revoked_at = :now, revoked_by = :actor
                        where session_hash = :id and revoked_at is null""")
                .param("now", Timestamp.from(clock.instant()))
                .param("actor", actorUserId)
                .param("id", hash(sessionPrimaryId))
                .update();
    }
}
