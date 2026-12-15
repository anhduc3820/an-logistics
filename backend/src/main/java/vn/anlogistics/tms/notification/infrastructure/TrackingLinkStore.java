package vn.anlogistics.tms.notification.infrastructure;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Đọc ghi {@code notification.tracking_links} (TRK-04, Đ-47). */
@Repository
public class TrackingLinkStore {

    public record LinkRow(
            UUID id,
            UUID companyId,
            UUID orderId,
            String code,
            @Nullable Instant expiresAt,
            @Nullable Instant revokedAt,
            long version) {}

    private static final String COLUMNS = "id, company_id, order_id, code, expires_at, revoked_at, version";

    private final JdbcClient jdbc;

    TrackingLinkStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Đường dẫn còn hiệu lực: chưa thu hồi và chưa hết hạn. Không lọc công ty vì người gọi công khai chưa có công ty. */
    public Optional<LinkRow> findActiveByCode(String code, Instant now) {
        return jdbc.sql("select " + COLUMNS + """
                         from notification.tracking_links
                        where code = :code and revoked_at is null
                          and (expires_at is null or expires_at > :now)""")
                .param("code", code)
                .param("now", Timestamp.from(now))
                .query((rs, n) -> map(rs))
                .optional();
    }

    public Optional<LinkRow> findActiveByOrder(UUID companyId, UUID orderId) {
        return jdbc.sql("select " + COLUMNS + """
                         from notification.tracking_links
                        where company_id = :companyId and order_id = :orderId and revoked_at is null""")
                .param("companyId", companyId)
                .param("orderId", orderId)
                .query((rs, n) -> map(rs))
                .optional();
    }

    public Optional<LinkRow> findById(UUID companyId, UUID id) {
        return jdbc.sql("select " + COLUMNS
                        + " from notification.tracking_links where company_id = :companyId and id = :id")
                .param("companyId", companyId)
                .param("id", id)
                .query((rs, n) -> map(rs))
                .optional();
    }

    /** Chèn nếu đơn chưa có đường dẫn hiệu lực; trả {@code false} khi đã có (hai người bấm cùng lúc). */
    public boolean insertIfAbsent(
            UUID id,
            UUID companyId,
            UUID orderId,
            String code,
            @Nullable Instant expiresAt,
            @Nullable UUID actorId,
            Instant now) {
        return jdbc.sql("""
                        insert into notification.tracking_links (
                            id, company_id, created_at, created_by, updated_at, updated_by, order_id, code, expires_at)
                        values (:id, :companyId, :now, :actorId, :now, :actorId, :orderId, :code, :expiresAt)
                        on conflict do nothing""")
                        .param("id", id)
                        .param("companyId", companyId)
                        .param("orderId", orderId)
                        .param("code", code)
                        .param("expiresAt", expiresAt == null ? null : Timestamp.from(expiresAt))
                        .param("actorId", actorId)
                        .param("now", Timestamp.from(now))
                        .update()
                == 1;
    }

    /** Xoá đường dẫn đã hết hạn hoặc thu hồi trước mốc (Đ-47: hết hạn hơn 90 ngày). */
    public int deleteExpiredBefore(Instant cutoff) {
        return jdbc.sql("""
                        delete from notification.tracking_links
                        where expires_at < :cutoff or revoked_at < :cutoff""").param("cutoff", Timestamp.from(cutoff)).update();
    }

    /** Đặt hạn cho đường dẫn còn hiệu lực của đơn; {@code null} khi đơn mở lại. */
    public void setExpiry(UUID companyId, UUID orderId, @Nullable Instant expiresAt, Instant now) {
        jdbc.sql("""
                        update notification.tracking_links
                        set expires_at = :expiresAt, updated_at = :now, version = version + 1
                        where company_id = :companyId and order_id = :orderId and revoked_at is null""")
                .param("companyId", companyId)
                .param("orderId", orderId)
                .param("expiresAt", expiresAt == null ? null : Timestamp.from(expiresAt))
                .param("now", Timestamp.from(now))
                .update();
    }

    /** @return số dòng đổi: 0 khi đã thu hồi hoặc sai phiên bản */
    public int revoke(UUID companyId, UUID id, long version, UUID actorId, Instant now) {
        return jdbc.sql("""
                        update notification.tracking_links
                        set revoked_at = :now, updated_at = :now, updated_by = :actorId, version = version + 1
                        where company_id = :companyId and id = :id and version = :version and revoked_at is null""")
                .param("companyId", companyId)
                .param("id", id)
                .param("version", version)
                .param("actorId", actorId)
                .param("now", Timestamp.from(now))
                .update();
    }

    private static LinkRow map(java.sql.ResultSet rs) throws java.sql.SQLException {
        var expires = rs.getTimestamp("expires_at");
        var revoked = rs.getTimestamp("revoked_at");
        return new LinkRow(
                rs.getObject("id", UUID.class),
                rs.getObject("company_id", UUID.class),
                rs.getObject("order_id", UUID.class),
                rs.getString("code"),
                expires == null ? null : expires.toInstant(),
                revoked == null ? null : revoked.toInstant(),
                rs.getLong("version"));
    }
}
