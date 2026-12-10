package vn.anlogistics.tms.tracking.application;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.fleet.FleetApi;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;
import vn.anlogistics.tms.tracking.infrastructure.DeviceStore;

/** {@code GET /tracking/device-mappings}: các ghép đang hiệu lực (TRK-02). */
@Component
public class GetDeviceMappingsUseCase {

    private final CompanyContext context;
    private final DeviceStore store;
    private final FleetApi fleet;

    GetDeviceMappingsUseCase(CompanyContext context, DeviceStore store, FleetApi fleet) {
        this.context = context;
        this.store = store;
        this.fleet = fleet;
    }

    @RequiresPermission(Permission.FLEET_WRITE)
    @Transactional(readOnly = true)
    public List<DeviceMappingViews.DeviceMappingView> handle() {
        UUID companyId = context.requireCompanyId();
        return store.activeMappings(companyId).stream()
                .map(m -> new DeviceMappingViews.DeviceMappingView(
                        m.deviceId(),
                        m.vehicleId(),
                        fleet.findVehicle(companyId, m.vehicleId())
                                .map(FleetApi.VehicleInfo::plate)
                                .orElse(null),
                        m.activeFrom()))
                .toList();
    }
}
