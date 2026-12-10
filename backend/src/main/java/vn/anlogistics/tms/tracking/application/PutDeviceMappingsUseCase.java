package vn.anlogistics.tms.tracking.application;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.fleet.FleetApi;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;
import vn.anlogistics.tms.tracking.infrastructure.DeviceStore;

/**
 * {@code PUT /tracking/device-mappings}: thay toàn bộ danh sách đang hiệu lực. Ghép bị bỏ hoặc đổi thì đóng bản ghi cũ
 * ({@code active_to}), không xoá (TRK-02).
 */
@Component
public class PutDeviceMappingsUseCase {

    public record Item(String deviceId, UUID vehicleId) {}

    private final CompanyContext context;
    private final DeviceStore store;
    private final FleetApi fleet;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    PutDeviceMappingsUseCase(
            CompanyContext context,
            DeviceStore store,
            FleetApi fleet,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events) {
        this.context = context;
        this.store = store;
        this.fleet = fleet;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    @RequiresPermission(Permission.FLEET_WRITE)
    @Transactional
    public void handle(List<Item> items) {
        UUID companyId = context.requireCompanyId();
        UUID actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var violations = new ArrayList<FieldViolation>();
        var devices = new HashSet<String>();
        var vehicles = new HashSet<UUID>();
        var plates = new ArrayList<String>();
        for (int i = 0; i < items.size(); i++) {
            var item = items.get(i);
            String field = "mappings[" + i + "].";
            if (!devices.add(item.deviceId().strip())) {
                violations.add(new FieldViolation(field + "deviceId", "DUPLICATE_DEVICE", "Mã thiết bị bị lặp"));
            }
            if (!vehicles.add(item.vehicleId())) {
                violations.add(new FieldViolation(field + "vehicleId", "DUPLICATE_VEHICLE", "Xe đã gắn thiết bị khác"));
            }
            var vehicle = fleet.findVehicle(companyId, item.vehicleId()).orElse(null);
            if (vehicle == null) {
                violations.add(new FieldViolation(field + "vehicleId", "VEHICLE_NOT_FOUND", "Không tìm thấy xe"));
            }
            plates.add(vehicle == null ? "" : vehicle.plateNormalized());
        }
        if (!violations.isEmpty()) {
            throw new BusinessRuleViolation(ErrorCode.VALIDATION_FAILED, violations);
        }

        Instant now = Instant.now(clock);
        var current = store.activeMappings(companyId).stream()
                .collect(Collectors.toMap(DeviceStore.Mapping::deviceId, Function.identity()));
        var wanted = items.stream().collect(Collectors.toMap(i -> i.deviceId().strip(), Item::vehicleId));
        // đóng trước rồi mới thêm, để không vướng ràng buộc một thiết bị và một xe chỉ có một ghép đang hiệu lực
        current.forEach((deviceId, mapping) -> {
            if (!mapping.vehicleId().equals(wanted.get(deviceId))) {
                store.closeMapping(companyId, mapping.id(), now, actorId);
            }
        });
        for (int i = 0; i < items.size(); i++) {
            var item = items.get(i);
            String deviceId = item.deviceId().strip();
            var existing = current.get(deviceId);
            if (existing == null || !existing.vehicleId().equals(item.vehicleId())) {
                store.insertMapping(
                        new DeviceStore.Mapping(ids.newId(), companyId, deviceId, item.vehicleId(), plates.get(i), now),
                        actorId);
            }
        }
        events.publishEvent(new AuditRecord(
                companyId,
                "DEVICE_MAPPINGS_CHANGED",
                "Company",
                companyId,
                current.values().stream()
                        .map(m -> m.deviceId() + ":" + m.vehicleId())
                        .sorted()
                        .toList(),
                items.stream()
                        .map(m -> m.deviceId() + ":" + m.vehicleId())
                        .sorted()
                        .toList(),
                null,
                null));
    }
}
