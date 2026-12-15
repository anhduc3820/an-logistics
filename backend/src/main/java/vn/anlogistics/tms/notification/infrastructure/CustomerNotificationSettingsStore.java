package vn.anlogistics.tms.notification.infrastructure;

import java.sql.Array;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.anlogistics.tms.notification.domain.CustomerNotificationSettings;
import vn.anlogistics.tms.notification.domain.MessageKind;

/** Bản sao cấu hình thông báo của khách ({@code notification.customer_notification_settings}; nguồn ở masterdata). */
@Repository
public class CustomerNotificationSettingsStore {

    private final JdbcClient jdbc;

    CustomerNotificationSettingsStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<CustomerNotificationSettings> find(UUID companyId, UUID customerId) {
        return jdbc.sql("""
                        select customer_id, company_id, email_enabled, emails, events
                        from notification.customer_notification_settings
                        where company_id = :companyId and customer_id = :customerId""")
                .param("companyId", companyId)
                .param("customerId", customerId)
                .query((rs, n) -> new CustomerNotificationSettings(
                        rs.getObject("customer_id", UUID.class),
                        rs.getObject("company_id", UUID.class),
                        rs.getBoolean("email_enabled"),
                        strings(rs.getArray("emails")),
                        strings(rs.getArray("events")).stream()
                                .map(MessageKind::valueOf)
                                .collect(Collectors.toSet())))
                .optional();
    }

    public void upsert(
            UUID companyId,
            UUID customerId,
            boolean emailEnabled,
            List<String> emails,
            List<String> events,
            Instant now) {
        jdbc.sql("""
                        insert into notification.customer_notification_settings (
                            customer_id, company_id, email_enabled, emails, events, updated_at)
                        values (:customerId, :companyId, :emailEnabled, cast(:emails as text[]), cast(:events as text[]), :now)
                        on conflict (customer_id) do update set
                            email_enabled = excluded.email_enabled, emails = excluded.emails,
                            events = excluded.events, updated_at = excluded.updated_at""")
                .param("customerId", customerId)
                .param("companyId", companyId)
                .param("emailEnabled", emailEnabled)
                .param("emails", literal(emails))
                .param("events", literal(events))
                .param("now", Timestamp.from(now))
                .update();
    }

    /** Mảng PostgreSQL dạng chữ: mỗi phần tử đặt trong ngoặc kép, thoát \ và ". */
    static String literal(List<String> values) {
        return values.stream()
                .map(v -> "\"" + v.replace("\\", "\\\\").replace("\"", "\\\"") + "\"")
                .collect(Collectors.joining(",", "{", "}"));
    }

    private static List<String> strings(Array array) throws java.sql.SQLException {
        return array == null ? List.of() : Arrays.asList((String[]) array.getArray());
    }
}
