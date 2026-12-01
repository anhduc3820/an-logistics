package vn.anlogistics.tms.archfixture.application;

import org.springframework.scheduling.annotation.Scheduled;
import vn.anlogistics.tms.shared.security.AuthenticatedOnly;

/** Lớp mẫu cho UseCaseRulesTest: việc nền không phải @SystemOnly. Không phải bean. */
public class ScheduledNotSystemOnly {

    @Scheduled(fixedDelayString = "PT1M")
    @AuthenticatedOnly
    public void tick() {}
}
