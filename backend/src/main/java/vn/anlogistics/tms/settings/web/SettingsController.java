package vn.anlogistics.tms.settings.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.settings.application.ListSettingsUseCase;
import vn.anlogistics.tms.settings.application.UpdateSettingsUseCase;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** PLT-05: đọc và cập nhật 22 tham số vận hành (tab 4 § Nền tảng). */
@RestController
@RequestMapping("/api/v1/settings")
class SettingsController {

    private final ListSettingsUseCase listSettings;
    private final UpdateSettingsUseCase updateSettings;

    SettingsController(ListSettingsUseCase listSettings, UpdateSettingsUseCase updateSettings) {
        this.listSettings = listSettings;
        this.updateSettings = updateSettings;
    }

    record UpdateSettingsRequest(@NotEmpty @Size(max = 50) Map<String, Object> values) {}

    @GetMapping
    @UseCaseEndpoint(ListSettingsUseCase.class)
    List<ListSettingsUseCase.SettingItem> list() {
        return listSettings.handle();
    }

    @PutMapping
    @UseCaseEndpoint(UpdateSettingsUseCase.class)
    List<ListSettingsUseCase.SettingItem> update(@Valid @RequestBody UpdateSettingsRequest body) {
        return updateSettings.handle(body.values());
    }
}
