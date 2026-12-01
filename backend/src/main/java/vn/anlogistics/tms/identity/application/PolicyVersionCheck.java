package vn.anlogistics.tms.identity.application;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.identity.infrastructure.PolicyReloader;
import vn.anlogistics.tms.shared.security.SystemOnly;

/**
 * So {@code identity.authz_policy_version} mỗi 60 giây, lệch thì nạp lại: bù khi mất tin Redis (ADR-21, tab 1 § Việc
 * chạy nền). Chạy trên <b>mọi</b> máy chủ (không ShedLock), vì mỗi máy giữ bản chính sách riêng trong bộ nhớ (Đ-32).
 */
@Component
public class PolicyVersionCheck {

    private final PolicyReloader reloader;

    PolicyVersionCheck(PolicyReloader reloader) {
        this.reloader = reloader;
    }

    // fixedRate: scheduler virtual threads chạy mỗi lượt trên luồng riêng, không xếp sau việc fixedDelay khác
    @Scheduled(fixedRateString = "${tms.authz.version-check-interval:PT60S}")
    @SystemOnly
    public void run() {
        reloader.reloadIfStale();
    }
}
