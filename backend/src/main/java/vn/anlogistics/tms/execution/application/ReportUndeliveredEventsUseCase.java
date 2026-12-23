package vn.anlogistics.tms.execution.application;

import io.micrometer.core.instrument.MeterRegistry;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.execution.domain.UndeliveredEvent;
import vn.anlogistics.tms.execution.infrastructure.DriverEventStore;
import vn.anlogistics.tms.execution.infrastructure.UndeliveredEventStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.execution.UndeliveredEventReceived;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * Use case {@code POST /api/v1/driver/events/undeliverable}: nhận những sự kiện mà {@code events:batch} không xử lý
 * được, để văn phòng thấy và điện thoại xoá được bản của mình (Đ-62). Chỉ trả những mã đã nhận chắc chắn. Không từ chối
 * ứng dụng cũ: sự kiện của nó cũng phải tới được văn phòng.
 */
@Service
public class ReportUndeliveredEventsUseCase {

    private static final Logger log = LoggerFactory.getLogger(ReportUndeliveredEventsUseCase.class);
    public static final String METRIC_UNDELIVERED = "tms.driver_events.undelivered";
    /** Mã lý do do điện thoại gửi; quá số này thì đếm chung vào {@code OTHER}. */
    static final int MAX_METRIC_REASONS = 60;

    private static final int MAX_PAYLOAD_BYTES = 64 * 1024;
    private static final String PAYLOAD_TOO_LARGE = "{\"payloadTooLarge\":true}";
    private static final String OWNER_UNKNOWN = "OWNER_UNKNOWN";
    private static final String LOCATION_SAMPLES = "LOCATION_SAMPLES";

    private final DriverEventStore driverEvents;
    private final UndeliveredEventStore store;
    private final DispatchApi dispatch;
    private final JsonMapper json;
    private final ApplicationEventPublisher events;
    private final MeterRegistry meters;
    private final Clock clock;
    private final IdGenerator ids;
    private final TransactionTemplate perItemTx;
    /** Cùng mức với {@code client-logs} nhưng đếm riêng: gửi log nhiều không được chặn việc bàn giao. */
    private final ClientLogRateLimiter rateLimiter = new ClientLogRateLimiter();

    private final Set<String> metricReasons = ConcurrentHashMap.newKeySet();

    ReportUndeliveredEventsUseCase(
            DriverEventStore driverEvents,
            UndeliveredEventStore store,
            DispatchApi dispatch,
            JsonMapper json,
            ApplicationEventPublisher events,
            MeterRegistry meters,
            Clock clock,
            IdGenerator ids,
            PlatformTransactionManager transactionManager) {
        this.driverEvents = driverEvents;
        this.store = store;
        this.dispatch = dispatch;
        this.json = json;
        this.events = events;
        this.meters = meters;
        this.clock = clock;
        this.ids = ids;
        this.perItemTx = new TransactionTemplate(transactionManager);
        this.perItemTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** @param items từng phần tử đúng như điện thoại gửi, chưa kiểm */
    public record Command(UUID deviceId, List<@Nullable Object> items) {}

    /** @return mã đã nhận, đúng như điện thoại gửi */
    @RequiresPermission(Permission.DRIVER_SELF)
    public List<String> execute(Command command, Actor actor) {
        UUID companyId = Objects.requireNonNull(actor.companyId());
        UUID userId = Objects.requireNonNull(actor.userId());
        Instant now = Instant.now(clock);
        if (!rateLimiter.tryAcquire(command.deviceId(), now)) {
            throw new BusinessRuleViolation(ErrorCode.RATE_LIMITED);
        }
        var accepted = new ArrayList<String>();
        for (Object raw : command.items()) {
            var event = UndeliveredEvent.read(raw, companyId);
            if (event.isPresent() && acceptIsolated(companyId, userId, command.deviceId(), event.get(), now)) {
                accepted.add(event.get().sentId());
            }
        }
        return List.copyOf(accepted);
    }

    /** Lỗi của một sự kiện không làm hỏng các sự kiện khác; sự kiện đó không được xác nhận nên điện thoại giữ lại. */
    private boolean acceptIsolated(UUID companyId, UUID userId, UUID deviceId, UndeliveredEvent event, Instant now) {
        try {
            if (LOCATION_SAMPLES.equals(event.type())) {
                // BR-28, EP-004-V09: văn phòng không làm gì được với mẫu vị trí hỏng, và không được lưu toạ độ
                count(event.reasonCode());
                return true;
            }
            boolean stored =
                    Boolean.TRUE.equals(perItemTx.execute(status -> store(companyId, userId, deviceId, event, now)));
            if (stored) {
                count(event.reasonCode());
            }
            return true;
        } catch (RuntimeException ex) {
            // chỉ ghi tên lớp lỗi: thông điệp có thể chứa dữ liệu của sự kiện
            if (TemporaryFailure.isTemporary(ex)) {
                log.warn(
                        "undelivered_event_postponed eventId={} error={}",
                        event.id(),
                        ex.getClass().getName());
                throw new BusinessRuleViolation(ErrorCode.SERVICE_UNAVAILABLE);
            }
            log.error(
                    "undelivered_event_failed eventId={} error={}",
                    event.id(),
                    ex.getClass().getName());
            return false;
        }
    }

    /** @return {@code false} khi sự kiện đã có ở máy chủ, dù đã áp dụng hay đã bàn giao trước đó */
    private boolean store(UUID companyId, UUID userId, UUID deviceId, UndeliveredEvent event, Instant now) {
        if (driverEvents.existsById(event.id())) {
            return false;
        }
        UUID driverUserId = OWNER_UNKNOWN.equals(event.reasonCode()) ? null : userId;
        var row = new UndeliveredEventStore.NewRow(
                companyId, userId, driverUserId, deviceId, event, payloadJson(event.payload()), now);
        if (!store.insertIfAbsent(row)) {
            store.replaceOpenContent(row);
            return false;
        }
        // chuyến không thuộc công ty: vẫn nhận, không báo gì cho điện thoại (BR-19)
        UUID tripId = event.tripId() != null
                        && dispatch.tripCrew(companyId, event.tripId()).isPresent()
                ? event.tripId()
                : null;
        events.publishEvent(new UndeliveredEventReceived(
                ids.newId(), now, companyId, event.id(), driverUserId, tripId, event.type(), event.deviceTime()));
        return true;
    }

    private String payloadJson(Map<String, Object> payload) {
        String text = json.writeValueAsString(payload);
        return text.getBytes(StandardCharsets.UTF_8).length > MAX_PAYLOAD_BYTES ? PAYLOAD_TOO_LARGE : text;
    }

    private void count(String reason) {
        boolean known = metricReasons.contains(reason)
                || (metricReasons.size() < MAX_METRIC_REASONS && metricReasons.add(reason));
        meters.counter(METRIC_UNDELIVERED, "reason", known ? reason : "OTHER").increment();
    }
}
