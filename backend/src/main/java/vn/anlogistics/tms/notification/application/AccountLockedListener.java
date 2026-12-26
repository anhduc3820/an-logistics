package vn.anlogistics.tms.notification.application;

import java.util.UUID;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.identity.IdentityApi;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.identity.AccountLocked;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.SystemOnly;

/** PLT-01: báo người quản trị tài khoản khi một tài khoản bị khoá vì sai mật khẩu quá nhiều (tab 7, Đ-72). */
@Component
class AccountLockedListener {

    static final String LISTENER_NAME = "notification.account-locked";

    private final ProcessedEventRegistry processedEvents;
    private final Notifier notifier;
    private final IdentityApi identity;

    AccountLockedListener(ProcessedEventRegistry processedEvents, Notifier notifier, IdentityApi identity) {
        this.processedEvents = processedEvents;
        this.notifier = notifier;
        this.identity = identity;
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(AccountLocked event) {
        if (!processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            return;
        }
        for (UUID userId : identity.userIdsWithPermission(event.companyId(), Permission.USER_MANAGE)) {
            notifier.notify(new Notifier.Message(
                    event.companyId(),
                    userId,
                    "ACCOUNT_LOCKED",
                    Notifier.Priority.HIGH,
                    "Một tài khoản bị khoá tạm vì sai mật khẩu quá nhiều lần",
                    "User",
                    event.userId()));
        }
    }
}
