package vn.anlogistics.tms.order.application;

import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.order.infrastructure.RecurringOrderStore;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.BusinessTime;
import vn.anlogistics.tms.shared.security.SystemOnly;

/**
 * ORD-06: mỗi giờ sinh đơn cho các mẫu định kỳ, từ hôm nay tới {@code order.recurring_lead_days} ngày sau (Đ-49).
 * Mỗi cặp (mẫu, ngày) một giao dịch riêng ({@link RecurringOrderGenerator}); chạy lại hay chạy trên hai máy không sinh
 * trùng nhờ ràng buộc duy nhất (BR-31). Không ghi nội dung đơn ra log.
 */
@Component
class GenerateRecurringOrdersJob {

    private static final Logger log = LoggerFactory.getLogger(GenerateRecurringOrdersJob.class);

    /** Giới hạn trên của khoá cài đặt, để lấy mẫu một lần cho mọi công ty. */
    private static final int MAX_LEAD_DAYS = 14;

    private final RecurringOrderStore store;
    private final RecurringOrderGenerator generator;
    private final SettingsApi settings;
    private final Clock clock;

    GenerateRecurringOrdersJob(
            RecurringOrderStore store, RecurringOrderGenerator generator, SettingsApi settings, Clock clock) {
        this.store = store;
        this.generator = generator;
        this.settings = settings;
        this.clock = clock;
    }

    @SystemOnly
    @Scheduled(cron = "0 5 * * * *", zone = "Asia/Ho_Chi_Minh")
    @SchedulerLock(name = "order.recurringGenerate", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    void run() {
        runOnce();
    }

    /** Một lượt sinh đơn; tách ra để kiểm thử gọi được mà không đi qua bộ hẹn giờ. */
    int runOnce() {
        LocalDate today = BusinessTime.today(clock);
        Map<UUID, Integer> leadByCompany = new HashMap<>();
        int created = 0;
        int failed = 0;
        for (var row : store.findActiveOverlapping(today, today.plusDays(MAX_LEAD_DAYS))) {
            int lead = leadByCompany.computeIfAbsent(
                    row.companyId(), id -> settings.get(id, SettingKey.ORDER_RECURRING_LEAD_DAYS));
            for (LocalDate date : row.schedule().pickupDates(today, today.plusDays(lead))) {
                try {
                    var outcome = generator.generate(row.companyId(), row.id(), date);
                    if (outcome == RecurringOrderGenerator.Outcome.CREATED) {
                        created++;
                    } else if (outcome == RecurringOrderGenerator.Outcome.FAILED) {
                        failed++;
                    }
                } catch (RuntimeException e) {
                    // lỗi hạ tầng của một cặp không chặn các cặp còn lại; lượt sau thử lại
                    failed++;
                    log.warn("Sinh đơn định kỳ lỗi, recurringId={} date={}", row.id(), date, e);
                }
            }
        }
        if (created > 0 || failed > 0) {
            log.info("Sinh đơn định kỳ: tạo {} đơn, {} lỗi", created, failed);
        }
        return created;
    }
}
