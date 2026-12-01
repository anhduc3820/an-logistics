package vn.anlogistics.tms.archfixture.application;

import org.springframework.modulith.events.ApplicationModuleListener;
import vn.anlogistics.tms.shared.security.AuthenticatedOnly;

/** Lớp mẫu cho UseCaseRulesTest: nơi nhận sự kiện không phải @SystemOnly. Không phải bean của ứng dụng. */
public class ListenerNotSystemOnly {
    @ApplicationModuleListener
    @AuthenticatedOnly
    public void on(String event) {}
}
