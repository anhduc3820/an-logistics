package vn.anlogistics.tms.notification.application;

import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.notification.application.IntegrationView.Integration;
import vn.anlogistics.tms.notification.application.IntegrationView.State;
import vn.anlogistics.tms.notification.infrastructure.OutboundMessageStore;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * {@code GET /integrations}: tích hợp nào đang tắt (ENG-505). Trạng thái đọc từ cấu hình; thời điểm gửi được và lỗi gần
 * nhất chỉ có cho email, vì phân hệ này chỉ ghi kết quả gửi của email.
 */
@Component
public class ListIntegrationsUseCase {

    private final CompanyContext context;
    private final Environment environment;
    private final OutboundMessageStore messages;

    ListIntegrationsUseCase(CompanyContext context, Environment environment, OutboundMessageStore messages) {
        this.context = context;
        this.environment = environment;
        this.messages = messages;
    }

    @RequiresPermission(Permission.SETTINGS_MANAGE)
    @Transactional(readOnly = true)
    public List<IntegrationView> handle() {
        var email = messages.lastOutcomes(context.requireCompanyId(), "EMAIL");
        return List.of(
                view(Integration.PUSH, "tms.push.sender", "webpush", null, null),
                view(Integration.EMAIL, "tms.mail.sender", "ses", email.lastSentAt(), email.lastFailedAt()),
                view(Integration.GEOCODING, "tms.geocoding.provider", "vietmap", null, null),
                // chưa có nhà cung cấp thật nào (ADR-08), nên luôn tắt
                new IntegrationView(Integration.VEHICLE_TRACKING, State.OFF, null, null),
                view(Integration.FILE_STORAGE, "tms.storage.mode", "s3", null, null));
    }

    private IntegrationView view(
            Integration name, String key, String real, @Nullable Instant lastSuccessAt, @Nullable Instant lastErrorAt) {
        // @ConditionalOnProperty so không phân biệt hoa thường
        var state = real.equalsIgnoreCase(environment.getProperty(key)) ? State.ON : State.OFF;
        return new IntegrationView(name, state, lastSuccessAt, lastErrorAt);
    }
}
