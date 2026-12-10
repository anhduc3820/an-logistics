package vn.anlogistics.tms.tracking.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;
import vn.anlogistics.tms.tracking.application.DeviceMappingViews;
import vn.anlogistics.tms.tracking.application.GetDeviceMappingsUseCase;
import vn.anlogistics.tms.tracking.application.PutDeviceMappingsUseCase;

/** Gắn mã thiết bị giám sát hành trình với xe (TRK-02; tab 4). */
@RestController
@RequestMapping("/api/v1/tracking/device-mappings")
class DeviceMappingController {

    record DeviceMappingRequest(
            @NotBlank @Size(max = 100) String deviceId,
            @NotNull UUID vehicleId) {}

    record DeviceMappingsRequest(@NotNull @Size(max = 200) List<@Valid DeviceMappingRequest> mappings) {}

    private final GetDeviceMappingsUseCase get;
    private final PutDeviceMappingsUseCase put;

    DeviceMappingController(GetDeviceMappingsUseCase get, PutDeviceMappingsUseCase put) {
        this.get = get;
        this.put = put;
    }

    @GetMapping
    @UseCaseEndpoint(GetDeviceMappingsUseCase.class)
    List<DeviceMappingViews.DeviceMappingView> list() {
        return get.handle();
    }

    @PutMapping
    @UseCaseEndpoint(PutDeviceMappingsUseCase.class)
    void replace(@Valid @RequestBody DeviceMappingsRequest body) {
        put.handle(body.mappings().stream()
                .map(m -> new PutDeviceMappingsUseCase.Item(m.deviceId(), m.vehicleId()))
                .toList());
    }
}
