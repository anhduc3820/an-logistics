package vn.anlogistics.tms.settlement.application;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.settlement.SettlementApi;
import vn.anlogistics.tms.settlement.domain.PeriodReadiness;
import vn.anlogistics.tms.settlement.infrastructure.PeriodReadinessStore;
import vn.anlogistics.tms.settlement.infrastructure.StatementStore;
import vn.anlogistics.tms.shared.BusinessTime;
import vn.anlogistics.tms.shared.EventBacklog;

/** Dựng báo cáo việc còn dở của kỳ, dùng chung cho màn hình và bước chốt (BR-24, Đ-71). */
@Component
class PeriodReadinessReader {

    private static final String LISTENERS = SettlementApi.class.getPackageName();

    private final PeriodReadinessStore store;
    private final EventBacklog backlog;
    private final SettingsApi settings;
    private final Clock clock;

    PeriodReadinessReader(PeriodReadinessStore store, EventBacklog backlog, SettingsApi settings, Clock clock) {
        this.store = store;
        this.backlog = backlog;
        this.settings = settings;
        this.clock = clock;
    }

    PeriodReadiness read(StatementStore.PeriodRow period) {
        var cutoff = LocalTime.parse(settings.get(period.companyId(), SettingKey.BUSINESS_DAY_CUTOFF_TIME));
        return PeriodReadiness.assess(
                period.periodEnd(),
                BusinessTime.businessDate(Instant.now(clock), cutoff),
                backlog.countUnprocessed(LISTENERS),
                store.lines(period.companyId(), period.id()));
    }
}
