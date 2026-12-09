package vn.anlogistics.tms.tracking.web;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;
import vn.anlogistics.tms.tracking.application.GetFleetMapUseCase;

/** {@code GET /api/v1/fleet-map}: vị trí mới nhất của mọi xe (TRK-01). */
@RestController
@RequestMapping("/api/v1/fleet-map")
class FleetMapController {

    private final GetFleetMapUseCase getFleetMap;

    FleetMapController(GetFleetMapUseCase getFleetMap) {
        this.getFleetMap = getFleetMap;
    }

    @GetMapping
    @UseCaseEndpoint(GetFleetMapUseCase.class)
    List<GetFleetMapUseCase.VehiclePosition> fleetMap() {
        return getFleetMap.handle();
    }
}
