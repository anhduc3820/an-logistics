package vn.anlogistics.tms.shared.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.json.JsonMapper;
import vn.anlogistics.tms.shared.SseMessage;
import vn.anlogistics.tms.shared.SseMessage.Type;

/** TRK-01: SseHub chỉ phát sau commit, chỉ cho đúng công ty và đúng quyền, Redis hỏng thì vẫn không ném lỗi. */
class SseHubTest {

    private final UUID company = UUID.randomUUID();
    private final UUID other = UUID.randomUUID();
    private final List<String> published = new ArrayList<>();
    private SseHub hub = new SseHub(
            payload -> {
                published.add(payload);
                // vòng lặp thay cho Redis: mọi máy (kể cả máy phát) nhận lại tin qua kênh
                hubRef().deliver(payload);
            },
            JsonMapper.builder().build());

    private SseHub hubRef() {
        return hub;
    }

    @AfterEach
    void clear() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    private static final class Recorder implements SseHub.Sink {
        final List<SseMessage> got = new ArrayList<>();
        boolean closed;

        @Override
        public boolean send(SseMessage message) {
            got.add(message);
            return !closed;
        }
    }

    private SseMessage trip(UUID companyId) {
        return new SseMessage(companyId, Type.TRIP, Map.of("tripId", "t1", "status", "DISPATCHED"));
    }

    @Test
    void deliversToSameCompanyOnly() {
        var mine = new Recorder();
        var theirs = new Recorder();
        hub.subscribe(company, EnumSet.of(Type.TRIP), mine);
        hub.subscribe(other, EnumSet.of(Type.TRIP), theirs);

        hub.publishAfterCommit(trip(company));

        assertThat(mine.got).hasSize(1);
        assertThat(mine.got.get(0).data()).containsEntry("tripId", "t1");
        assertThat(theirs.got).isEmpty();
    }

    @Test
    void deliversOnlyTypesTheSubscriberMayRead() {
        var mapOnly = new Recorder();
        hub.subscribe(company, EnumSet.of(Type.POSITION), mapOnly);

        hub.publishAfterCommit(trip(company));
        hub.publishAfterCommit(new SseMessage(company, Type.POSITION, Map.of("vehicleId", "v1")));

        assertThat(mapOnly.got).extracting(SseMessage::type).containsExactly(Type.POSITION);
    }

    @Test
    void heartbeatReachesEverySubscriberRegardlessOfPermission() {
        var a = new Recorder();
        var b = new Recorder();
        hub.subscribe(company, EnumSet.of(Type.TRIP), a);
        hub.subscribe(other, EnumSet.of(Type.POSITION), b);

        hub.heartbeat();

        assertThat(a.got).extracting(SseMessage::type).containsExactly(Type.HEARTBEAT);
        assertThat(b.got).extracting(SseMessage::type).containsExactly(Type.HEARTBEAT);
    }

    @Test
    void publishesOnlyAfterCommit() {
        var mine = new Recorder();
        hub.subscribe(company, EnumSet.of(Type.TRIP), mine);
        TransactionSynchronizationManager.initSynchronization();

        hub.publishAfterCommit(trip(company));
        assertThat(mine.got).isEmpty();

        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        assertThat(mine.got).hasSize(1);
    }

    @Test
    void rollbackPublishesNothing() {
        var mine = new Recorder();
        hub.subscribe(company, EnumSet.of(Type.TRIP), mine);
        TransactionSynchronizationManager.initSynchronization();

        hub.publishAfterCommit(trip(company));
        TransactionSynchronizationManager.getSynchronizations()
                .forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));

        assertThat(mine.got).isEmpty();
        assertThat(published).isEmpty();
    }

    @Test
    void closedSubscriberIsDroppedAndOthersKeepReceiving() {
        var dead = new Recorder();
        dead.closed = true;
        var alive = new Recorder();
        hub.subscribe(company, EnumSet.of(Type.TRIP), dead);
        hub.subscribe(company, EnumSet.of(Type.TRIP), alive);

        hub.publishAfterCommit(trip(company));
        hub.publishAfterCommit(trip(company));

        assertThat(dead.got).hasSize(1); // bị bỏ sau lần gửi hỏng đầu tiên
        assertThat(alive.got).hasSize(2);
        assertThat(hub.subscriberCount()).isEqualTo(1);
    }

    @Test
    void redisFailureNeverThrowsAndFallsBackToLocalDelivery() {
        var local = new Recorder();
        var broken = new SseHub(
                payload -> {
                    throw new IllegalStateException("redis down");
                },
                JsonMapper.builder().build());
        broken.subscribe(company, EnumSet.of(Type.TRIP), local);

        broken.publishAfterCommit(trip(company));

        assertThat(local.got).hasSize(1); // máy này vẫn gửi được cho người đang nối vào chính nó
    }
}
