package vn.anlogistics.tms.reporting.application;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.anlogistics.tms.reporting.domain.ConsistencyCheck;
import vn.anlogistics.tms.reporting.infrastructure.ConsistencyQueries;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.reporting.ConsistencyIssueFound;
import vn.anlogistics.tms.shared.security.SystemOnly;

/**
 * Mỗi đêm đếm các bản ghi lệch nhau giữa các phân hệ (ENG-111), sau mốc ngày nghiệp vụ. Không tự sửa: mỗi
 * bản ghi lệch phát một {@link ConsistencyIssueFound} để điều phối có việc cần xử lý. Kiểm tra không chạy được thì số đo là {@code NaN} (không đẩy đi) chứ không phải 0.
 */
@Component
class ConsistencyCheckJob {

    private static final Logger log = LoggerFactory.getLogger(ConsistencyCheckJob.class);

    /** Sự kiện giữa các phân hệ còn đang tới, kể cả vài lần phát lại đầu tiên. */
    private static final Duration SETTLING = Duration.ofMinutes(15);

    private static final Duration LOOK_BACK = Duration.ofDays(60);
    private static final int MAX_LOGGED = 50;

    private final ConsistencyQueries queries;
    private final Clock clock;
    private final MeterRegistry meters;
    private final TransactionTemplate readOnly;
    private final TransactionTemplate writing;
    private final ApplicationEventPublisher events;
    private final IdGenerator ids;
    private final Map<ConsistencyCheck, AtomicReference<Double>> counts = new EnumMap<>(ConsistencyCheck.class);

    ConsistencyCheckJob(
            ConsistencyQueries queries,
            Clock clock,
            MeterRegistry meters,
            PlatformTransactionManager transactionManager,
            ApplicationEventPublisher events,
            IdGenerator ids) {
        this.queries = queries;
        this.clock = clock;
        this.meters = meters;
        this.readOnly = new TransactionTemplate(transactionManager);
        this.readOnly.setReadOnly(true);
        this.writing = new TransactionTemplate(transactionManager);
        this.events = events;
        this.ids = ids;
        for (var check : ConsistencyCheck.values()) {
            var count = new AtomicReference<>(Double.NaN);
            counts.put(check, count);
            Gauge.builder("tms.consistency.violations", count, AtomicReference::get)
                    .description("Bản ghi lệch nhau giữa các phân hệ ở lần kiểm gần nhất")
                    .tag("check", check.tag())
                    .register(meters);
        }
    }

    @SystemOnly
    @Scheduled(cron = "0 30 4 * * *", zone = "Asia/Ho_Chi_Minh")
    @SchedulerLock(name = "reporting.consistencyCheck", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    void check() {
        Instant now = Instant.now(clock);
        boolean complete = true;
        for (var entry : counts.entrySet()) {
            complete &= run(entry.getKey(), entry.getValue(), now);
        }
        if (complete) {
            meters.counter("tms.consistency.runs").increment();
        }
    }

    /** Mỗi kiểm tra một giao dịch: một kiểm tra lỗi không làm hỏng các kiểm tra sau. */
    private boolean run(ConsistencyCheck check, AtomicReference<Double> count, Instant now) {
        List<ConsistencyQueries.Violation> violations;
        try {
            var found = readOnly.execute(status -> {
                queries.limitDuration();
                return queries.find(check, now.minus(LOOK_BACK), now.minus(SETTLING));
            });
            violations = found == null ? List.of() : found;
            count.set((double) violations.size());
            if (violations.isEmpty()) {
                log.info("Consistency check {}: 0 violations", check.tag());
            } else {
                log.warn(
                        "Consistency check {}: {} violations, oldest first: {}",
                        check.tag(),
                        violations.size(),
                        violations.stream()
                                .map(ConsistencyQueries.Violation::itemId)
                                .limit(MAX_LOGGED)
                                .toList());
            }
        } catch (RuntimeException e) {
            count.set(Double.NaN);
            log.error("Consistency check {} failed", check.tag(), e);
            return false;
        }
        return publish(check, violations, now);
    }

    /** Một bản ghi có thể có nhiều dòng (đơn còn việc ở hai chuyến): chỉ báo một lần. Số đo vẫn đúng khi bước này lỗi. */
    private boolean publish(ConsistencyCheck check, List<ConsistencyQueries.Violation> violations, Instant now) {
        try {
            var reported = new HashSet<UUID>();
            writing.executeWithoutResult(status -> violations.stream()
                    .filter(v -> reported.add(v.itemId()))
                    .forEach(v -> events.publishEvent(new ConsistencyIssueFound(
                            ids.newId(),
                            now,
                            v.companyId(),
                            check.tag(),
                            check.entityType(),
                            v.itemId(),
                            check.tripOf(v.itemId(), v.relatedId()),
                            check.orderOf(v.itemId())))));
            return true;
        } catch (RuntimeException e) {
            log.error("Consistency check {}: could not report the violations", check.tag(), e);
            return false;
        }
    }
}
