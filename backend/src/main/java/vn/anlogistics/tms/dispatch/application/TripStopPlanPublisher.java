package vn.anlogistics.tms.dispatch.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import vn.anlogistics.tms.dispatch.domain.StopStatus;
import vn.anlogistics.tms.dispatch.domain.StopTaskStatus;
import vn.anlogistics.tms.dispatch.infrastructure.TripStopStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.dispatch.StopTaskChanged;
import vn.anlogistics.tms.shared.events.dispatch.StopTaskCompleted;
import vn.anlogistics.tms.shared.events.dispatch.TripAccepted;
import vn.anlogistics.tms.shared.events.dispatch.TripCancelled;
import vn.anlogistics.tms.shared.events.dispatch.TripChanged;
import vn.anlogistics.tms.shared.events.dispatch.TripCompleted;
import vn.anlogistics.tms.shared.events.dispatch.TripDispatched;
import vn.anlogistics.tms.shared.events.dispatch.TripRecalled;
import vn.anlogistics.tms.shared.events.dispatch.TripRejected;
import vn.anlogistics.tms.shared.events.dispatch.TripStarted;
import vn.anlogistics.tms.shared.events.dispatch.TripStopPlanChanged;
import vn.anlogistics.tms.shared.events.dispatch.TripTransferred;

/**
 * Phát {@code TripStopPlanChanged} (Đ-47) mỗi khi kế hoạch điểm dừng của chuyến có thể đổi: nghe chính các sự kiện
 * chuyến và việc tại điểm của {@code dispatch}, gom theo giao dịch rồi phát một lần cho mỗi chuyến ngay trước khi
 * commit, nên sự kiện mang trạng thái cuối của giao dịch và cùng giao dịch với thay đổi (outbox).
 */
@Component
class TripStopPlanPublisher {

    private static final Object KEY = TripStopPlanPublisher.class;

    private static final Set<StopStatus> OPEN =
            Set.of(StopStatus.PENDING, StopStatus.EN_ROUTE, StopStatus.ARRIVED, StopStatus.IN_SERVICE);
    private static final Set<StopTaskStatus> LIVE_TASKS =
            Set.of(StopTaskStatus.PENDING, StopTaskStatus.DONE, StopTaskStatus.DONE_WITH_ISSUES, StopTaskStatus.FAILED);

    private final TripStore store;
    private final TripStopStore stopStore;
    private final ApplicationEventPublisher events;
    private final IdGenerator ids;
    private final Clock clock;

    TripStopPlanPublisher(
            TripStore store, TripStopStore stopStore, ApplicationEventPublisher events, IdGenerator ids, Clock clock) {
        this.store = store;
        this.stopStore = stopStore;
        this.events = events;
        this.ids = ids;
        this.clock = clock;
    }

    @EventListener
    void on(TripPlanTouched e) {
        request(e.companyId(), e.tripId());
    }

    @EventListener
    void on(StopTaskChanged e) {
        if (e.tripId() != null) {
            request(e.companyId(), e.tripId());
        }
    }

    @EventListener
    void on(StopTaskCompleted e) {
        request(e.companyId(), e.tripId());
    }

    @EventListener
    void on(TripChanged e) {
        request(e.companyId(), e.tripId());
    }

    @EventListener
    void on(TripStarted e) {
        request(e.companyId(), e.tripId());
    }

    @EventListener
    void on(TripCompleted e) {
        request(e.companyId(), e.tripId());
    }

    @EventListener
    void on(TripCancelled e) {
        request(e.companyId(), e.tripId());
    }

    @EventListener
    void on(TripDispatched e) {
        request(e.companyId(), e.tripId());
    }

    @EventListener
    void on(TripRecalled e) {
        request(e.companyId(), e.tripId());
    }

    @EventListener
    void on(TripAccepted e) {
        request(e.companyId(), e.tripId());
    }

    @EventListener
    void on(TripRejected e) {
        request(e.companyId(), e.tripId());
    }

    @EventListener
    void on(TripTransferred e) {
        request(e.companyId(), e.tripId());
        request(e.companyId(), e.newTripId());
    }

    /** Ghi nhận chuyến cần phát; ngoài giao dịch thì phát ngay. */
    @SuppressWarnings("unchecked")
    private void request(UUID companyId, UUID tripId) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            publish(companyId, tripId);
            return;
        }
        var pending = (Set<Pending>) TransactionSynchronizationManager.getResource(KEY);
        if (pending == null) {
            var created = new LinkedHashSet<Pending>();
            TransactionSynchronizationManager.bindResource(KEY, created);
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void beforeCommit(boolean readOnly) {
                    // sao chép vì phát sự kiện có thể kéo thêm yêu cầu
                    for (var p : List.copyOf(created)) {
                        publish(p.companyId(), p.tripId());
                    }
                }

                @Override
                public void afterCompletion(int status) {
                    TransactionSynchronizationManager.unbindResourceIfPossible(KEY);
                }
            });
            pending = created;
        }
        pending.add(new Pending(companyId, tripId));
    }

    void publish(UUID companyId, UUID tripId) {
        var trip = store.findById(companyId, tripId).orElse(null);
        if (trip == null) {
            return;
        }
        var tasks = stopStore.findTasks(companyId, tripId);
        var stops = stopStore.findStops(companyId, tripId).stream()
                .map(s -> new TripStopPlanChanged.Stop(
                        s.id(),
                        s.actualSeq() != null ? s.actualSeq() : s.seq(),
                        tasks.stream()
                                .filter(t -> t.stopId().equals(s.id()) && LIVE_TASKS.contains(t.status()))
                                .map(TripStore.TaskRow::orderId)
                                .distinct()
                                .toList(),
                        !OPEN.contains(s.status())))
                .sorted(Comparator.comparingInt(TripStopPlanChanged.Stop::seq))
                .toList();
        events.publishEvent(new TripStopPlanChanged(
                ids.newId(),
                Instant.now(clock),
                companyId,
                tripId,
                trip.status().name(),
                trip.vehicleId(),
                stops));
    }

    private record Pending(UUID companyId, UUID tripId) {}
}
