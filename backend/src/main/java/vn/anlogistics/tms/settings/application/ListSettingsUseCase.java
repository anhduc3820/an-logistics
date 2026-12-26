package vn.anlogistics.tms.settings.application;

import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.infrastructure.SettingsStore;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.security.AuthenticatedOnly;

/** PLT-05: trả toàn bộ khoá cài đặt kèm kiểu, giới hạn và mặc định để giao diện sinh biểu mẫu ({@code GET /settings}). */
@Component
public class ListSettingsUseCase {

    public record SettingItem(
            String key,
            SettingKey.ValueType type,
            Object value,
            Object defaultValue,
            @Nullable Integer min,
            @Nullable Integer max,
            List<String> allowedValues,
            boolean affectsBilling,
            long version) {}

    private final CompanyContext context;
    private final SettingsStore store;

    ListSettingsUseCase(CompanyContext context, SettingsStore store) {
        this.context = context;
        this.store = store;
    }

    @AuthenticatedOnly
    public List<SettingItem> handle() {
        var existing = store.findAllByCompany(context.requireCompanyId());
        return SettingKey.all().stream()
                .map(meta -> {
                    var row = existing.get(meta.key());
                    return new SettingItem(
                            meta.key(),
                            meta.type(),
                            row == null ? meta.defaultValue() : row.value(),
                            meta.defaultValue(),
                            meta.min(),
                            meta.max(),
                            meta.allowedValues(),
                            meta.affectsBilling(),
                            row == null ? 0L : row.version());
                })
                .toList();
    }
}
