package vn.anlogistics.tms.execution.application;

import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import vn.anlogistics.tms.execution.domain.AppVersionComparator;
import vn.anlogistics.tms.execution.domain.ClockSkewPolicy;
import vn.anlogistics.tms.execution.domain.DriverEventBatchEngine;
import vn.anlogistics.tms.execution.domain.DriverEventBatchResult;
import vn.anlogistics.tms.execution.domain.DriverEventStoredResult;
import vn.anlogistics.tms.execution.domain.EventLocation;
import vn.anlogistics.tms.execution.infrastructure.ConsentLookupStore;
import vn.anlogistics.tms.execution.infrastructure.DriverEventStore;
import vn.anlogistics.tms.execution.infrastructure.ShiftStore;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.execution.DataAnomalyDetected;
import vn.anlogistics.tms.shared.events.execution.SyncConflictDetected;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * Use case tiếp nhận lô sự kiện từ ứng dụng tài xế ({@code POST /api/v1/driver/events:batch}): sắp xếp theo
 * {@code deviceTime}, xử lý từng sự kiện trong giao dịch riêng, kiểm BR-15, BR-17, BR-28, đếm số đo
 * {@code tms.driver_events.received} và vẫn xử lý trọn lô khi phiên bản ứng dụng thấp hơn
 * {@code driver.min_app_version} (Đ-02, Đ-03).
 */
@Service
public class ProcessDriverEventsBatchUseCase {

    private static final Logger log = LoggerFactory.getLogger(ProcessDriverEventsBatchUseCase.class);
    public static final String METRIC_EVENTS_RECEIVED = "tms.driver_events.received";

    private final DriverEventStore driverEventStore;
    private final ShiftStore shiftStore;
    private final ConsentLookupStore consentLookupStore;
    private final SettingsApi settingsApi;
    private final ApplicationEventPublisher eventPublisher;
    private final MeterRegistry meterRegistry;
    private final Clock clock;
    private final IdGenerator ids;
    private final TransactionTemplate perEventTx;
    private final Map<String, DriverEventHandler> handlersByType;

    public ProcessDriverEventsBatchUseCase(
            DriverEventStore driverEventStore,
            ShiftStore shiftStore,
            ConsentLookupStore consentLookupStore,
            SettingsApi settingsApi,
            ApplicationEventPublisher eventPublisher,
            MeterRegistry meterRegistry,
            Clock clock,
            IdGenerator ids,
            PlatformTransactionManager transactionManager,
            List<DriverEventHandler> handlers) {
        this.driverEventStore = driverEventStore;
        this.shiftStore = shiftStore;
        this.consentLookupStore = consentLookupStore;
        this.settingsApi = settingsApi;
        this.eventPublisher = eventPublisher;
        this.meterRegistry = meterRegistry;
        this.clock = clock;
        this.ids = ids;
        this.perEventTx = new TransactionTemplate(transactionManager);
        this.perEventTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.handlersByType = new HashMap<>();
        for (DriverEventHandler handler : handlers) {
            for (String type : handler.supportedTypes()) {
                this.handlersByType.put(type, handler);
            }
        }
    }

    public record BatchCommand(UUID deviceId, List<DriverEventBatchEngine.IncomingEvent> events) {}

    public record EventResultItem(
            UUID eventId,
            DriverEventBatchResult result,
            List<String> flags,
            @Nullable String reasonCode) {
        public EventResultItem {
            flags = List.copyOf(flags);
        }
    }

    public record BatchResult(
            List<EventResultItem> results, Instant serverTime, boolean upgradeRequired, String minAppVersion) {
        public BatchResult {
            results = List.copyOf(results);
        }
    }

    @RequiresPermission(Permission.DRIVER_SELF)
    public BatchResult execute(BatchCommand command, @Nullable String appVersionHeader, Actor actor) {
        if (command.events().size() > DriverEventBatchEngine.MAX_BATCH_SIZE) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation(
                            "events",
                            "MAX_SIZE",
                            "Tối đa " + DriverEventBatchEngine.MAX_BATCH_SIZE + " sự kiện mỗi lần gửi")));
        }

        UUID companyId = actor.companyId();
        Instant serverTime = Instant.now(clock);
        String minAppVersion = settingsApi.get(companyId, SettingKey.DRIVER_MIN_APP_VERSION);
        int maxSkewMinutes = settingsApi.get(companyId, SettingKey.SYNC_CLOCK_SKEW_MIN);
        boolean upgradeRequired = !AppVersionComparator.isSupported(appVersionHeader, minAppVersion);

        List<DriverEventBatchEngine.IncomingEvent> ordered = DriverEventBatchEngine.sortByDeviceTime(command.events());
        List<EventResultItem> results = new ArrayList<>(ordered.size());

        for (DriverEventBatchEngine.IncomingEvent incoming : ordered) {
            DriverEventBatchEngine.EventOutcome outcome = processInNewTransaction(
                    companyId, actor.userId(), command.deviceId(), incoming, serverTime, maxSkewMinutes);

            meterRegistry
                    .counter(METRIC_EVENTS_RECEIVED, "result", outcome.result().name())
                    .increment();

            if (outcome.result() == DriverEventBatchResult.REJECTED) {
                log.warn(
                        "driver_event_rejected eventId={} type={} reason={} appVersion={}",
                        incoming.eventId(),
                        incoming.type(),
                        outcome.rejectReason(),
                        incoming.appVersion() != null ? incoming.appVersion() : appVersionHeader);
            }

            results.add(
                    new EventResultItem(outcome.eventId(), outcome.result(), outcome.flags(), outcome.rejectReason()));
        }

        return new BatchResult(results, serverTime, upgradeRequired, minAppVersion);
    }

    private DriverEventBatchEngine.EventOutcome processInNewTransaction(
            UUID companyId,
            UUID driverUserId,
            UUID deviceId,
            DriverEventBatchEngine.IncomingEvent incoming,
            Instant serverTime,
            int maxSkewMinutes) {
        DriverEventBatchEngine.EventOutcome outcome = perEventTx.execute(status -> {
            var openShift = shiftStore.findOpenShift(companyId, driverUserId);
            boolean hasActiveConsent = consentLookupStore.hasActiveConsent(companyId, driverUserId);

            DriverEventBatchEngine.EventStorePort storePort = new DriverEventBatchEngine.EventStorePort() {
                @Override
                public boolean existsById(UUID eventId) {
                    return driverEventStore.existsById(eventId);
                }

                @Override
                public boolean insertIfAbsent(
                        DriverEventBatchEngine.IncomingEvent event,
                        DriverEventStoredResult storedResult,
                        List<String> flags,
                        @Nullable EventLocation acceptedLocation) {
                    boolean inserted = driverEventStore.insertIfAbsent(
                            event.eventId(),
                            companyId,
                            driverUserId,
                            deviceId,
                            event.tripId(),
                            event.stopId(),
                            event.stopTaskId(),
                            event.type(),
                            event.payload(),
                            event.deviceTime(),
                            serverTime,
                            storedResult,
                            flags);
                    if (inserted && acceptedLocation != null) {
                        var activeShiftNow =
                                openShift.isPresent() ? openShift : shiftStore.findOpenShift(companyId, driverUserId);
                        if (activeShiftNow.isPresent()) {
                            driverEventStore.insertEventLocation(
                                    event.eventId(), companyId, event.deviceTime(), acceptedLocation);
                        }
                    }
                    if (inserted && openShift.isPresent() && !"SHIFT_ENDED".equals(event.type())) {
                        shiftStore.touchLastActivity(openShift.get().id(), serverTime, driverUserId);
                    }
                    return inserted;
                }
            };

            boolean eligibleForLocation = openShift.isPresent() || "TRIP_STARTED".equals(incoming.type());
            DriverEventBatchEngine.EventOutcome evaluated = DriverEventBatchEngine.processSingle(
                    incoming,
                    serverTime,
                    maxSkewMinutes,
                    eligibleForLocation,
                    hasActiveConsent,
                    storePort,
                    (event, acceptedLocation) -> {
                        DriverEventHandler handler = handlersByType.get(event.type());
                        if (handler == null) {
                            return DriverEventBatchEngine.HandlerDecision.rejected("UNSUPPORTED_EVENT_TYPE");
                        }
                        var ctx = new DriverEventContext(
                                companyId,
                                driverUserId,
                                deviceId,
                                serverTime,
                                openShift,
                                hasActiveConsent,
                                event,
                                acceptedLocation);
                        return handler.handle(ctx);
                    });

            if (evaluated.flags().contains(ClockSkewPolicy.FLAG_CLOCK_SKEW)
                    && evaluated.result() != DriverEventBatchResult.DUPLICATE
                    && evaluated.result() != DriverEventBatchResult.REJECTED) {
                eventPublisher.publishEvent(new DataAnomalyDetected(
                        ids.newId(),
                        serverTime,
                        companyId,
                        driverUserId,
                        incoming.tripId(),
                        incoming.eventId(),
                        "CLOCK_SKEW",
                        "deviceTime lệch vượt ngưỡng sync.clock_skew_min"));
            }

            // phát sau khi biết kết quả cuối: sự kiện trùng gửi song song không được báo xung đột giả
            if (evaluated.result() == DriverEventBatchResult.CONFLICT) {
                eventPublisher.publishEvent(new SyncConflictDetected(
                        ids.newId(),
                        serverTime,
                        companyId,
                        driverUserId,
                        incoming.tripId(),
                        incoming.eventId(),
                        incoming.type()));
            }

            return evaluated;
        });

        if (outcome == null) {
            throw new IllegalStateException("Transaction returned null outcome for event " + incoming.eventId());
        }
        return outcome;
    }
}
