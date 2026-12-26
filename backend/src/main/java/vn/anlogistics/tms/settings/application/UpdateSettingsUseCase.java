package vn.anlogistics.tms.settings.application;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.domain.SettingValidator;
import vn.anlogistics.tms.settings.infrastructure.SettingsStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** PLT-05: cập nhật tham số vận hành ({@code PUT /settings}), kiểm giới hạn, ghi nhật ký và xoá cache sau commit. */
@Component
public class UpdateSettingsUseCase {

    private final CompanyContext context;
    private final SettingsStore store;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    UpdateSettingsUseCase(CompanyContext context, SettingsStore store, ApplicationEventPublisher events, Clock clock) {
        this.context = context;
        this.store = store;
        this.events = events;
        this.clock = clock;
    }

    @RequiresPermission(Permission.SETTINGS_MANAGE)
    @Transactional
    public List<ListSettingsUseCase.SettingItem> handle(Map<String, Object> updates) {
        var companyId = context.requireCompanyId();
        var actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var validated = new LinkedHashMap<SettingKey<?>, Object>();
        for (var entry : updates.entrySet()) {
            var meta = SettingKey.find(entry.getKey())
                    .orElseThrow(() -> new BusinessRuleViolation(
                            ErrorCode.VALIDATION_FAILED,
                            List.of(new FieldViolation(
                                    entry.getKey(), "UNKNOWN_SETTING", "Khoá cài đặt không tồn tại"))));
            validated.put(meta, SettingValidator.validateAndNormalize(meta, entry.getValue()));
        }

        var beforeMap = store.findAllByCompany(companyId);
        var now = clock.instant();
        var auditBefore = new LinkedHashMap<String, Object>();
        var auditAfter = new LinkedHashMap<String, Object>();

        for (var entry : validated.entrySet()) {
            var key = entry.getKey().key();
            var oldRow = beforeMap.get(key);
            auditBefore.put(key, oldRow == null ? entry.getKey().defaultValue() : oldRow.value());
            auditAfter.put(key, entry.getValue());
            store.upsertSetting(companyId, key, entry.getValue(), now, actorId);
        }

        if (!auditAfter.isEmpty()) {
            events.publishEvent(new AuditRecord(
                    companyId, "SETTINGS_UPDATED", "Settings", companyId, auditBefore, auditAfter, null, null));
        }

        var refreshed = store.findAllByCompany(companyId);
        return SettingKey.all().stream()
                .map(meta -> {
                    var row = refreshed.get(meta.key());
                    return new ListSettingsUseCase.SettingItem(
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
