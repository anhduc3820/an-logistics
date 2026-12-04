package vn.anlogistics.tms.masterdata.application;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.masterdata.domain.PeriodCalculator;
import vn.anlogistics.tms.masterdata.domain.PeriodType;
import vn.anlogistics.tms.masterdata.infrastructure.ContractStore;
import vn.anlogistics.tms.shared.BusinessTime;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** MDM-05: danh sách hợp đồng kèm xem trước 3 kỳ bảng kê kế tiếp ({@code GET /contracts}). */
@Component
public class ListContractsUseCase {

    public record ContractView(
            UUID id,
            UUID customerId,
            String code,
            LocalDate validFrom,
            @Nullable LocalDate validTo,
            String periodType,
            short periodAnchorDay,
            String assignmentRule,
            String statementTemplate,
            List<String> fileKeys,
            @Nullable String notes,
            @Nullable Instant archivedAt,
            long version,
            List<PeriodCalculator.PeriodBounds> nextThreePeriods) {

        static ContractView from(ContractStore.ContractRow c, LocalDate today) {
            var preview = PeriodCalculator.nextPeriods(today, PeriodType.parse(c.periodType()), c.periodAnchorDay(), 3);
            return new ContractView(
                    c.id(),
                    c.customerId(),
                    c.code(),
                    c.validFrom(),
                    c.validTo(),
                    c.periodType(),
                    c.periodAnchorDay(),
                    c.assignmentRule(),
                    c.statementTemplate(),
                    c.fileKeys(),
                    c.notes(),
                    c.archivedAt(),
                    c.version(),
                    preview);
        }
    }

    private final CompanyContext context;
    private final ContractStore store;
    private final Clock clock;

    ListContractsUseCase(CompanyContext context, ContractStore store, Clock clock) {
        this.context = context;
        this.store = store;
        this.clock = clock;
    }

    @RequiresPermission(Permission.MASTERDATA_READ)
    public List<ContractView> handle(@Nullable UUID customerId, boolean includeArchived) {
        var today = BusinessTime.today(clock);
        return store.list(context.requireCompanyId(), customerId, includeArchived).stream()
                .map(c -> ContractView.from(c, today))
                .toList();
    }
}
