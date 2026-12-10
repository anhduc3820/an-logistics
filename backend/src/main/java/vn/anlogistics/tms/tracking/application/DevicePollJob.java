package vn.anlogistics.tms.tracking.application;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.SseMessage;
import vn.anlogistics.tms.shared.SsePublisher;
import vn.anlogistics.tms.shared.security.SystemOnly;
import vn.anlogistics.tms.tracking.domain.VehiclePositionProvider;
import vn.anlogistics.tms.tracking.infrastructure.DeviceStore;

/**
 * Hỏi nguồn thiết bị theo chu kỳ {@code tracking.poll_interval_s}, ghi điểm {@code DEVICE} và vị trí mới nhất (TRK-02).
 * Không cấu hình nguồn thì không làm gì. Gọi nguồn ngoài giao dịch.
 */
@Component
class DevicePollJob {

    private static final String SOURCE = "device";
    /** Lưu 1% phản hồi gốc (tab 6): lần hỏi thứ nhất của mỗi 100 lần. */
    private static final int RAW_SAMPLE_EVERY = 100;

    private final @Nullable VehiclePositionProvider provider;
    private final DeviceStore store;
    private final SettingsApi settings;
    private final SsePublisher sse;
    private final Clock clock;
    private final TransactionTemplate tx;
    private final @Nullable Counter received;

    DevicePollJob(
            ObjectProvider<VehiclePositionProvider> providers,
            DeviceStore store,
            SettingsApi settings,
            SsePublisher sse,
            Clock clock,
            PlatformTransactionManager transactionManager,
            MeterRegistry meters) {
        this.provider = providers.getIfAvailable();
        this.store = store;
        this.settings = settings;
        this.sse = sse;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactionManager);
        // chỉ đăng ký số đo khi có nguồn, để cảnh báo "không có dữ liệu" không kêu khi chưa bật thiết bị
        this.received = provider == null ? null : meters.counter("tms.tracking.positions.received");
    }

    @SystemOnly
    @Scheduled(fixedDelayString = "PT5S")
    @SchedulerLock(name = "tracking_device_poll", lockAtMostFor = "PT5M")
    void poll() {
        var source = provider;
        if (source == null) {
            return;
        }
        var mappings = store.allActiveMappings().stream()
                .collect(Collectors.toMap(DeviceStore.Mapping::deviceId, Function.identity()));
        if (mappings.isEmpty()) {
            return;
        }
        Instant now = Instant.now(clock);
        var state = store.pollState(SOURCE).orElse(null);
        UUID companyId = mappings.values().iterator().next().companyId();
        var interval = Duration.ofSeconds(settings.get(companyId, SettingKey.TRACKING_POLL_INTERVAL_S));
        if (state != null && Duration.between(state.polledAt(), now).compareTo(interval) < 0) {
            return;
        }
        var batch = source.fetch(new VehiclePositionProvider.ProviderCursor(state == null ? null : state.cursor()));
        tx.executeWithoutResult(status -> save(mappings, batch, state == null ? 0 : state.pollCount(), now));
        if (received != null) {
            received.increment(batch.positions().size());
        }
    }

    private void save(
            Map<String, DeviceStore.Mapping> mappings,
            VehiclePositionProvider.PositionBatch batch,
            long pollCount,
            Instant now) {
        var newest = new HashMap<DeviceStore.Mapping, VehiclePositionProvider.DevicePosition>();
        for (var position : batch.positions()) {
            var mapping = mappings.get(position.deviceId());
            if (mapping == null) {
                continue;
            }
            UUID tripId = store.runningTripOf(mapping.companyId(), mapping.vehicleId())
                    .orElse(null);
            if (store.insertDevicePoint(mapping.companyId(), mapping.vehicleId(), tripId, position, now)) {
                newest.merge(mapping, position, (a, b) -> a.recordedAt().isAfter(b.recordedAt()) ? a : b);
            }
        }
        newest.forEach((mapping, position) -> {
            store.upsertDevicePosition(mapping.companyId(), mapping.vehicleId(), position);
            sse.publishAfterCommit(new SseMessage(
                    mapping.companyId(),
                    SseMessage.Type.POSITION,
                    Map.of(
                            "vehicleId", mapping.vehicleId().toString(),
                            "source", "DEVICE",
                            "recordedAt", position.recordedAt().toString())));
        });
        String raw = batch.rawJson();
        if (raw != null && pollCount % RAW_SAMPLE_EVERY == 0) {
            store.insertRawSample(raw);
        }
        store.savePollState(SOURCE, batch.next().value(), now);
    }
}
