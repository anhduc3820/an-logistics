package vn.anlogistics.tms.settings.application;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.settings.infrastructure.SettingsStore;

/** Cài đặt {@link SettingsApi} có cache Redis {@code settings} và {@code reason-codes} (PLT-05, báo cáo công nghệ § 2.7). */
@Component
class SettingsFacade implements SettingsApi {

    private final SettingsStore store;

    SettingsFacade(SettingsStore store) {
        this.store = store;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T get(UUID companyId, SettingKey<T> key) {
        var raw = store.findRawJson(companyId, key.key());
        if (raw == null) {
            return key.defaultValue();
        }
        return (T) store.decodeValue(key.key(), raw);
    }

    @Override
    public List<ReasonCodeSummary> listActiveReasonCodes(UUID companyId) {
        return store.listReasonCodes(companyId, null).stream()
                .filter(row -> row.archivedAt() == null)
                .map(row -> new ReasonCodeSummary(
                        row.id(),
                        row.groupCode(),
                        row.code(),
                        row.label(),
                        row.requiresPhoto(),
                        row.requiresNote(),
                        row.sortOrder()))
                .toList();
    }
}
