package vn.anlogistics.tms.identity.infrastructure;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Đọc ghi {@code identity.push_subscriptions}. {@code endpoint}, khoá: không ghi log. */
@Repository
public class PushSubscriptionStore {

    public record SubscriptionRow(UUID id, String endpoint, String p256dh, String auth) {}

    private final JdbcClient jdbc;

    PushSubscriptionStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Mỗi thiết bị một đăng ký; địa chỉ đã gắn với tài khoản khác (đổi người trên cùng máy) thì chuyển sang. */
    public void replace(
            UUID id,
            UUID companyId,
            UUID userId,
            UUID deviceId,
            String endpoint,
            String p256dh,
            String auth,
            Instant now) {
        jdbc.sql("""
                        delete from identity.push_subscriptions
                        where endpoint = :endpoint
                           or (company_id = :companyId and user_id = :userId and device_id = :deviceId)""")
                .param("endpoint", endpoint)
                .param("companyId", companyId)
                .param("userId", userId)
                .param("deviceId", deviceId)
                .update();
        jdbc.sql("""
                        insert into identity.push_subscriptions (
                            id, company_id, user_id, device_id, endpoint, p256dh, auth, created_at)
                        values (:id, :companyId, :userId, :deviceId, :endpoint, :p256dh, :auth, :now)""")
                .param("id", id)
                .param("companyId", companyId)
                .param("userId", userId)
                .param("deviceId", deviceId)
                .param("endpoint", endpoint)
                .param("p256dh", p256dh)
                .param("auth", auth)
                .param("now", Timestamp.from(now))
                .update();
    }

    /** @param deviceId {@code null} thì bỏ mọi đăng ký của người dùng */
    public void deleteOfUser(UUID companyId, UUID userId, @Nullable UUID deviceId) {
        jdbc.sql("""
                        delete from identity.push_subscriptions
                        where company_id = :companyId and user_id = :userId
                          and (cast(:deviceId as uuid) is null or device_id = :deviceId)""")
                .param("companyId", companyId)
                .param("userId", userId)
                .param("deviceId", deviceId)
                .update();
    }

    public void delete(UUID companyId, UUID id) {
        jdbc.sql("delete from identity.push_subscriptions where company_id = :companyId and id = :id")
                .param("companyId", companyId)
                .param("id", id)
                .update();
    }

    public List<SubscriptionRow> ofUser(UUID companyId, UUID userId) {
        return jdbc.sql("""
                        select id, endpoint, p256dh, auth from identity.push_subscriptions
                        where company_id = :companyId and user_id = :userId""")
                .param("companyId", companyId)
                .param("userId", userId)
                .query((rs, rowNum) -> new SubscriptionRow(
                        rs.getObject("id", UUID.class),
                        rs.getString("endpoint"),
                        rs.getString("p256dh"),
                        rs.getString("auth")))
                .list();
    }
}
