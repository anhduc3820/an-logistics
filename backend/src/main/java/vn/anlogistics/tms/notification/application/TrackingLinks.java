package vn.anlogistics.tms.notification.application;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.notification.domain.TrackingCode;
import vn.anlogistics.tms.notification.infrastructure.TrackedOrderStore;
import vn.anlogistics.tms.notification.infrastructure.TrackingLinkStore;
import vn.anlogistics.tms.notification.infrastructure.TrackingLinkStore.LinkRow;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.IdGenerator;

/**
 * Lấy hoặc tạo đường dẫn theo dõi của đơn: mỗi đơn có tối đa một đường dẫn đang hiệu lực, tạo lười (Đ-54). Hạn tính từ
 * lúc đơn kết thúc cộng {@code tracking_link.expire_days}; đơn chưa kết thúc thì chưa có hạn. Chạy trong giao dịch của
 * người gọi.
 */
@Component
class TrackingLinks {

    private static final int MAX_ATTEMPTS = 3;

    private final TrackedOrderStore orders;
    private final TrackingLinkStore links;
    private final SettingsApi settings;
    private final IdGenerator ids;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();
    private final String publicUrl;

    TrackingLinks(
            TrackedOrderStore orders,
            TrackingLinkStore links,
            SettingsApi settings,
            IdGenerator ids,
            Clock clock,
            @Value("${tms.public-url}") String publicUrl) {
        this.orders = orders;
        this.links = links;
        this.settings = settings;
        this.ids = ids;
        this.clock = clock;
        this.publicUrl = publicUrl.endsWith("/") ? publicUrl.substring(0, publicUrl.length() - 1) : publicUrl;
    }

    Optional<TrackingLinkView> find(UUID companyId, UUID orderId) {
        return links.findActiveByOrder(companyId, orderId).map(this::view);
    }

    TrackingLinkView getOrCreate(UUID companyId, UUID orderId, @Nullable UUID actorId) {
        var existing = links.findActiveByOrder(companyId, orderId);
        if (existing.isPresent()) {
            return view(existing.get());
        }
        var order = orders.find(companyId, orderId).orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        Instant now = Instant.now(clock);
        Instant expiresAt = order.finishedAt() == null ? null : expiryFrom(companyId, order.finishedAt());
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            String code = TrackingCode.generate(random);
            if (links.insertIfAbsent(ids.newId(), companyId, orderId, code, expiresAt, actorId, now)) {
                return view(links.findActiveByOrder(companyId, orderId).orElseThrow());
            }
            var raced = links.findActiveByOrder(companyId, orderId);
            if (raced.isPresent()) {
                return view(raced.get());
            }
        }
        throw new IllegalStateException("Không sinh được mã đường dẫn theo dõi");
    }

    /** Đồng bộ hạn đường dẫn khi đơn kết thúc hoặc mở lại ({@code finishedAt} trống). */
    void syncExpiry(UUID companyId, UUID orderId, @Nullable Instant finishedAt) {
        links.setExpiry(
                companyId, orderId, finishedAt == null ? null : expiryFrom(companyId, finishedAt), Instant.now(clock));
    }

    /** Hạn của đường dẫn khi đơn kết thúc lúc {@code finishedAt}. */
    Instant expiryFrom(UUID companyId, Instant finishedAt) {
        return finishedAt.plus(Duration.ofDays(settings.get(companyId, SettingKey.TRACKING_LINK_EXPIRE_DAYS)));
    }

    private TrackingLinkView view(LinkRow row) {
        return new TrackingLinkView(
                row.id(), row.orderId(), row.code(), publicUrl + "/t/" + row.code(), row.expiresAt(), row.version());
    }
}
