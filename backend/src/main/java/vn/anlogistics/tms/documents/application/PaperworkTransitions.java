package vn.anlogistics.tms.documents.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.documents.domain.PaperworkStatus;
import vn.anlogistics.tms.documents.infrastructure.PaperworkStore;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.documents.PaperworkStatusChanged;

/** Ghi một chuỗi bước chuyển: mỗi bước một dòng nhật ký (BR-30) và một {@code PaperworkStatusChanged}. */
@Component
class PaperworkTransitions {

    private final PaperworkStore store;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    PaperworkTransitions(PaperworkStore store, IdGenerator ids, Clock clock, ApplicationEventPublisher events) {
        this.store = store;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    /**
     * @param before bản ghi đang lưu
     * @param after bản ghi với trạng thái cuối và các cột mốc đã điền
     * @param steps các trạng thái đi qua, theo thứ tự
     */
    @Transactional(propagation = Propagation.MANDATORY)
    void save(
            UUID companyId,
            PaperworkStore.Row before,
            PaperworkStore.Row after,
            List<PaperworkStatus> steps,
            @Nullable UUID actorId) {
        Instant now = Instant.now(clock);
        if (!store.update(companyId, after, now, actorId)) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT);
        }
        PaperworkStatus from = before.status();
        for (var step : steps) {
            events.publishEvent(new AuditRecord(
                    companyId, "PAPERWORK_" + step.name(), "Paperwork", before.id(), from, step, null, after.note()));
            events.publishEvent(new PaperworkStatusChanged(
                    ids.newId(), now, companyId, before.orderId(), before.customerId(), step.name(), after.driverId()));
            from = step;
        }
    }
}
