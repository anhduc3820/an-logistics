package vn.anlogistics.tms.shared.application;

import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;

/**
 * Mẫu nơi nhận idempotent dùng chung (tab 4 § Sự kiện nghiệp vụ; bảng shared.processed_events, Đ-31). Gọi đầu mỗi
 * listener, trong giao dịch của listener: lần đầu trả true; sự kiện đã xử lý (phát lại, gửi trùng) trả false. Listener
 * lỗi thì giao dịch rollback, dấu "đã xử lý" mất theo, nên lần phát lại vẫn chạy.
 */
@Component
public class ProcessedEvents implements ProcessedEventRegistry {

    private final JdbcClient jdbc;

    ProcessedEvents(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public boolean firstTime(String listener, UUID eventId) {
        return jdbc.sql("""
                        insert into shared.processed_events (listener, event_id) values (:listener, :event)
                        on conflict (listener, event_id) do nothing""").param("listener", listener).param("event", eventId).update() == 1;
    }
}
