package vn.anlogistics.tms.archfixture.application;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;
import vn.anlogistics.tms.shared.security.SystemOnly;

/** Lớp mẫu cho UseCaseRulesTest: đúng mọi luật. Không phải bean. */
public class GoodUseCase {

    @RequiresPermission(Permission.TRIP_DISPATCH)
    @Transactional
    public void handle() {}

    @Scheduled(fixedDelayString = "PT1M")
    @SystemOnly
    public void tick() {}

    @Transactional(propagation = Propagation.MANDATORY)
    void withinCallerTransaction() {}
}
