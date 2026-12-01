package vn.anlogistics.tms.identity.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import vn.anlogistics.tms.identity.infrastructure.PolicyReloader;

/** Việc sau commit của một lần đổi quyền (ADR-21): bộ nhớ chỉ nhận dữ liệu đã commit; rollback thì không làm gì. */
@Component
class PolicyChangePublisher {

    private static final Logger log = LoggerFactory.getLogger(PolicyChangePublisher.class);

    private final PolicyReloader reloader;

    PolicyChangePublisher(PolicyReloader reloader) {
        this.reloader = reloader;
    }

    void afterCommit(long version) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    reloader.reload();
                } catch (RuntimeException e) { // đã commit: không trả lỗi cho người dùng, lần so phiên bản sẽ bù
                    log.warn("Authorization policy reload failed after commit of version {}", version, e);
                }
            }
        });
    }
}
