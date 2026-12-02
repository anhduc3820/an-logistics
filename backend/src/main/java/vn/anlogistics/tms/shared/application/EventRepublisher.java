package vn.anlogistics.tms.shared.application;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicLong;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.shared.security.SystemOnly;

/**
 * Việc nền phát lại sự kiện mà nơi nhận xử lý lỗi hoặc bị treo, mỗi phút, tối đa 10 lần; quá 10 lần thì để số đo cảnh
 * báo (tab 4 § Sự kiện nghiệp vụ bước 4, tab 1 § Việc chạy nền, tab 8 § Giám sát). Chạy dưới tư cách hệ thống, ShedLock
 * để nhiều máy chủ chỉ một nơi chạy.
 */
@Component
public class EventRepublisher {

    public static final int MAX_RETRIES = 10;
    // completion_attempts của Modulith tính cả lần chạy đầu: bắt đầu từ 1, mỗi lần phát lại cộng 1
    private static final int MAX_COMPLETION_ATTEMPTS = 1 + MAX_RETRIES;
    static final Duration FAILED_ALERT_AFTER = Duration.ofMinutes(10);
    private static final int RESUBMIT_BATCH = 100; // bằng cỡ lô mặc định của Modulith

    private final FailedEventPublications failed;
    private final JdbcClient jdbc;
    private final Clock clock;
    private final AtomicLong failedTooLong = new AtomicLong();
    private final AtomicLong exhausted = new AtomicLong();

    EventRepublisher(FailedEventPublications failed, JdbcClient jdbc, Clock clock, MeterRegistry meters) {
        this.failed = failed;
        this.jdbc = jdbc;
        this.clock = clock;
        Gauge.builder("tms.events.failed", failedTooLong, AtomicLong::get)
                .description("Bản ghi sự kiện FAILED quá 10 phút")
                .register(meters);
        Gauge.builder("tms.events.exhausted", exhausted, AtomicLong::get)
                .description("Bản ghi sự kiện FAILED đã phát lại đủ 10 lần")
                .register(meters);
    }

    @Scheduled(fixedDelayString = "PT1M", initialDelayString = "PT1M")
    @SchedulerLock(name = "shared.event-republish", lockAtMostFor = "PT5M")
    @SystemOnly
    public void republish() {
        // Đếm trước khi phát lại: phát lại đổi FAILED thành RESUBMITTED và nơi nhận chạy bất đồng bộ, đếm sau sẽ sót
        refreshGauges();
        // Modulith đọc một lô bản FAILED cũ nhất rồi mới lọc số lượt. Bản hết lượt vẫn FAILED và không bị dọn, nên lô
        // phải đủ chỗ cho tất cả chúng cộng một lô bản còn lượt, nếu không bản lỗi mới hơn không bao giờ được đọc tới
        failed.resubmit(ResubmissionOptions.defaults()
                .withBatchSize(Math.toIntExact(exhausted.get() + RESUBMIT_BATCH))
                .withFilter(p -> p.getCompletionAttempts() < MAX_COMPLETION_ATTEMPTS));
    }

    private void refreshGauges() {
        var alertBefore = Timestamp.from(Instant.now(clock).minus(FAILED_ALERT_AFTER));
        // Tuổi tính từ publication_date (nơi nhận chạy ngay sau commit nên đó là lúc lỗi đầu); last_resubmission_date
        // bị làm mới mỗi lần phát lại
        failedTooLong.set(
                jdbc.sql("""
                        select count(*) from shared.event_publication
                        where status = 'FAILED' and publication_date < :before""").param("before", alertBefore).query(Long.class).single());
        exhausted.set(jdbc.sql("""
                        select count(*) from shared.event_publication
                        where status = 'FAILED' and completion_attempts >= :max""")
                .param("max", MAX_COMPLETION_ATTEMPTS)
                .query(Long.class)
                .single());
    }
}
