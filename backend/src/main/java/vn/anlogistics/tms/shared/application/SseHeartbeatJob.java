package vn.anlogistics.tms.shared.application;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.shared.SseSubscriptions;
import vn.anlogistics.tms.shared.security.SystemOnly;

/**
 * Gửi {@code heartbeat} mỗi 25 giây cho các kết nối SSE của máy này, giữ kết nối qua proxy (tab 4). Mỗi máy tự gửi cho
 * kết nối của mình nên không cần ShedLock và không đi qua Redis.
 */
@Component
public class SseHeartbeatJob {

    private final SseSubscriptions subscriptions;

    SseHeartbeatJob(SseSubscriptions subscriptions) {
        this.subscriptions = subscriptions;
    }

    @Scheduled(fixedRateString = "PT25S", initialDelayString = "PT25S")
    @SystemOnly
    public void heartbeat() {
        subscriptions.heartbeat();
    }
}
