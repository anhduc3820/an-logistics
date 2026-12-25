package vn.anlogistics.tms.shared.application;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.ClassUtils;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * {@code POST /system/failed-events/{id}/replay}: chạy lại một lần nơi nhận của một sự kiện đã hết lượt. Lỗi nữa thì bản
 * ghi về {@code FAILED} và phát lại được lần nữa; nơi nhận idempotent nên bấm hai lần cho kết quả như một lần (Đ-31).
 */
@Component
public class ReplayFailedEventUseCase {

    private final CompanyContext context;
    private final FailedEventStore store;
    private final FailedEventPublications failed;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate tx;

    ReplayFailedEventUseCase(
            CompanyContext context,
            FailedEventStore store,
            FailedEventPublications failed,
            ApplicationEventPublisher events,
            PlatformTransactionManager transactionManager) {
        this.context = context;
        this.store = store;
        this.failed = failed;
        this.events = events;
        this.tx = new TransactionTemplate(transactionManager);
    }

    /** Không mở giao dịch chung: Modulith tự ghi trạng thái và nơi nhận chạy bất đồng bộ trong giao dịch của nó. */
    @RequiresPermission(Permission.SETTINGS_MANAGE)
    public void handle(UUID id) {
        UUID companyId = context.requireCompanyId();
        var row = store.find(id).orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        if (!"FAILED".equals(row.status()) || row.attempts() < EventRepublisher.MAX_COMPLETION_ATTEMPTS) {
            throw rejected("EVENT_NOT_EXHAUSTED", "Sự kiện đã xử lý xong hoặc còn lượt phát lại tự động");
        }
        if (!ListFailedEventsUseCase.isReplayable(row)) {
            throw rejected("EVENT_HANDLER_MISSING", "Bản đang chạy không còn sự kiện hoặc nơi nhận này");
        }
        tx.executeWithoutResult(status -> events.publishEvent(new AuditRecord(
                companyId,
                "EVENT_REPLAYED",
                "EventPublication",
                id,
                null,
                Map.of(
                        "listener", ListFailedEventsUseCase.shortListener(row.listenerId()),
                        "eventType", ClassUtils.getShortName(row.eventType()),
                        "attempts", row.attempts()),
                null,
                null)));
        // Modulith đọc một lô bản FAILED cũ nhất rồi mới lọc, nên lô phải đủ chỗ cho mọi bản FAILED
        failed.resubmit(ResubmissionOptions.defaults()
                .withBatchSize(Math.toIntExact(store.countFailed() + 1))
                .withFilter(p -> p.getIdentifier().equals(id)));
    }

    private static BusinessRuleViolation rejected(String code, String message) {
        return new BusinessRuleViolation(
                ErrorCode.INVALID_STATE_TRANSITION, List.of(new FieldViolation("id", code, message)));
    }
}
