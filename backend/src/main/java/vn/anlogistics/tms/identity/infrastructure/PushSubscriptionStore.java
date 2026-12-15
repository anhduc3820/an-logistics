package vn.anlogistics.tms.identity.infrastructure;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Đọc ghi {@code identity.push_subscriptions}. {@code endpoint}, khoá, mã APNs: không ghi log. */
@Repository
public class PushSubscriptionStore {

    /** @param channel {@code WEB_PUSH} hoặc {@code APNS} (Đ-55); trường không thuộc kênh thì {@code null} */
    public record SubscriptionRow(
            UUID id,
            String channel,
            @Nullable String endpoint,
            @Nullable String p256dh,
            @Nullable String auth,
            @Nullable String apnsToken) {}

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
        deleteSameTarget(companyId, userId, deviceId, endpoint, null);
        jdbc.sql("""
                        insert into identity.push_subscriptions (
                            id, company_id, user_id, device_id, channel, endpoint, p256dh, auth, created_at)
                        values (:id, :companyId, :userId, :deviceId, 'WEB_PUSH', :endpoint, :p256dh, :auth, :now)""")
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

    /** Như {@link #replace} cho thiết bị iOS: mã APNs thay cho địa chỉ và khoá (Đ-55). */
    public void replaceApns(UUID id, UUID companyId, UUID userId, UUID deviceId, String apnsToken, Instant now) {
        deleteSameTarget(companyId, userId, deviceId, null, apnsToken);
        jdbc.sql("""
                        insert into identity.push_subscriptions (
                            id, company_id, user_id, device_id, channel, apns_token, created_at)
                        values (:id, :companyId, :userId, :deviceId, 'APNS', :apnsToken, :now)""")
                .param("id", id)
                .param("companyId", companyId)
                .param("userId", userId)
                .param("deviceId", deviceId)
                .param("apnsToken", apnsToken)
                .param("now", Timestamp.from(now))
                .update();
    }

    private void deleteSameTarget(
            UUID companyId, UUID userId, UUID deviceId, @Nullable String endpoint, @Nullable String apnsToken) {
        jdbc.sql("""
                        delete from identity.push_subscriptions
                        where (cast(:endpoint as text) is not null and endpoint = :endpoint)
                           or (cast(:apnsToken as text) is not null and apns_token = :apnsToken)
                           or (company_id = :companyId and user_id = :userId and device_id = :deviceId)""")
                .param("endpoint", endpoint)
                .param("apnsToken", apnsToken)
                .param("companyId", companyId)
                .param("userId", userId)
                .param("deviceId", deviceId)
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
                        select id, channel, endpoint, p256dh, auth, apns_token from identity.push_subscriptions
                        where company_id = :companyId and user_id = :userId""")
                .param("companyId", companyId)
                .param("userId", userId)
                .query((rs, rowNum) -> new SubscriptionRow(
                        rs.getObject("id", UUID.class),
                        rs.getString("channel"),
                        rs.getString("endpoint"),
                        rs.getString("p256dh"),
                        rs.getString("auth"),
                        rs.getString("apns_token")))
                .list();
    }
}
