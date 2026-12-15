package vn.anlogistics.tms.order.application;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.masterdata.MasterdataApi;
import vn.anlogistics.tms.order.infrastructure.RecurringOrderStore;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.security.SystemOnly;

/**
 * ORD-06: sinh một đơn cho một mẫu một ngày lấy hàng, trong giao dịch riêng để lỗi của mẫu này không cuốn theo mẫu
 * khác. BR-31: dòng lần chạy {@code (mẫu, ngày)} là duy nhất, có đơn rồi thì không sinh thêm. BR-32: mẫu tạm dừng,
 * lưu trữ, ngoài hiệu lực hay ngày bỏ qua thì không sinh; hợp đồng hết hạn hoặc không qua BR-01/BR-02 thì ghi mã lỗi
 * vào dòng lần chạy, không tạo đơn, lần sau thử lại đúng dòng đó.
 */
@Component
public class RecurringOrderGenerator {

    public enum Outcome {
        CREATED,
        ALREADY_GENERATED,
        NOT_DUE,
        FAILED
    }

    static final String CONTRACT_EXPIRED = "CONTRACT_EXPIRED";

    private final RecurringOrderStore store;
    private final OrderCreationService creation;
    private final MasterdataApi masterdataApi;
    private final IdGenerator ids;
    private final Clock clock;

    RecurringOrderGenerator(
            RecurringOrderStore store,
            OrderCreationService creation,
            MasterdataApi masterdataApi,
            IdGenerator ids,
            Clock clock) {
        this.store = store;
        this.creation = creation;
        this.masterdataApi = masterdataApi;
        this.ids = ids;
        this.clock = clock;
    }

    @SystemOnly
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Outcome generate(UUID companyId, UUID recurringId, LocalDate pickupDate) {
        var row = store.find(companyId, recurringId).orElse(null);
        // đọc lại trong giao dịch: mẫu có thể vừa bị tạm dừng, lưu trữ hay thêm ngày bỏ qua (BR-32)
        if (row == null
                || row.archivedAt() != null
                || row.pausedAt() != null
                || !row.schedule().pickupDates(pickupDate, pickupDate).contains(pickupDate)) {
            return Outcome.NOT_DUE;
        }
        Instant now = Instant.now(clock);
        store.reserveRun(companyId, ids.newId(), recurringId, pickupDate, now);
        var run = store.lockRun(recurringId, pickupDate).orElseThrow();
        if (run.orderId() != null) {
            return Outcome.ALREADY_GENERATED;
        }
        if (row.contractId() != null && !masterdataApi.contractActiveOn(companyId, row.contractId(), pickupDate)) {
            store.markRunFailed(run.id(), CONTRACT_EXPIRED, now);
            return Outcome.FAILED;
        }
        try {
            var created = creation.create(
                    companyId,
                    row.createdBy(),
                    RecurringOrderSupport.toCommand(row.customerId(), row.contractId(), row.template(), pickupDate));
            store.markRunCreated(run.id(), created.order().id(), now);
            return Outcome.CREATED;
        } catch (BusinessRuleViolation e) {
            // kiểm tra chạy trước mọi lần ghi nên chưa có gì cần hoàn tác (OrderCreationService)
            store.markRunFailed(run.id(), errorCode(e), now);
            return Outcome.FAILED;
        }
    }

    private static String errorCode(BusinessRuleViolation e) {
        String code =
                e.details().isEmpty() ? e.code().name() : e.details().getFirst().code();
        return code.length() > 80 ? code.substring(0, 80) : code;
    }
}
