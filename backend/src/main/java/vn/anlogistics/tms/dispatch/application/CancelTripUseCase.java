package vn.anlogistics.tms.dispatch.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.dispatch.domain.StopTaskStatus;
import vn.anlogistics.tms.dispatch.domain.Trip;
import vn.anlogistics.tms.dispatch.domain.TripStatus;
import vn.anlogistics.tms.dispatch.domain.TripTransition;
import vn.anlogistics.tms.dispatch.infrastructure.TripStopStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.dispatch.StopTaskChanged;
import vn.anlogistics.tms.shared.events.dispatch.TripCancelled;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * Huỷ chuyến ({@code POST /trips/{id}/cancel}, DSP-01). Bắt buộc lý do nhóm {@code CANCEL} (Đ-38); huỷ khi xe đã chạy
 * là huỷ muộn. Việc chưa làm bị huỷ để điểm đơn quay lại danh sách chờ; việc đã làm giữ nguyên. Còn hàng trên xe thì
 * phải xác nhận {@link #CARGO_ON_BOARD}, rồi mỗi đơn đã lên hàng có một việc cần xử lý (Đ-60, DEC-07).
 */
@Component
public class CancelTripUseCase {

    public record Command(
            UUID tripId,
            @Nullable String reasonCode,
            @Nullable String reasonNote,
            List<String> acknowledgedWarnings,
            long version) {}

    static final String CARGO_ON_BOARD = "CARGO_ON_BOARD";

    /** Giá trị sau của nhật ký khi huỷ chuyến còn hàng: kèm các đơn điều phối đã xác nhận. */
    record CancelledWithCargo(TripViews.TripDetailView trip, List<UUID> loadedOrderIds) {}

    private static final String GROUP = "CANCEL";

    private final CompanyContext context;
    private final TripStore store;
    private final TripStopStore stopStore;
    private final TripOrderChanges changes;
    private final StrandedOrders stranded;
    private final SettingsApi settings;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    CancelTripUseCase(
            CompanyContext context,
            TripStore store,
            TripStopStore stopStore,
            TripOrderChanges changes,
            StrandedOrders stranded,
            SettingsApi settings,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events) {
        this.context = context;
        this.store = store;
        this.stopStore = stopStore;
        this.changes = changes;
        this.stranded = stranded;
        this.settings = settings;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    @RequiresPermission(Permission.TRIP_DISPATCH)
    @Transactional
    public TripViews.TripDetailView handle(Command cmd) {
        UUID companyId = context.requireCompanyId();
        UUID actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var trip = TripSupport.lock(store, companyId, cmd.tripId(), cmd.version());
        Trip.apply(trip.status(), trip.kind(), new TripTransition.Cancel());
        String reasonCode = requireReason(companyId, cmd);
        var loaded = requireCargoAcknowledged(companyId, trip, cmd.acknowledgedWarnings());

        Instant now = Instant.now(clock);
        var before = TripViews.detail(store, stopStore, trip);
        var tasks = stopStore.findTasks(companyId, trip.id()).stream()
                .filter(t -> t.status() != StopTaskStatus.CANCELLED && t.status() != StopTaskStatus.TRANSFERRED)
                .toList();
        var pending =
                tasks.stream().filter(t -> t.status() == StopTaskStatus.PENDING).toList();
        pending.forEach(task -> stopStore.cancelTask(companyId, task.id(), now));
        for (var task : tasks) {
            var status = task.status() == StopTaskStatus.PENDING ? StopTaskStatus.CANCELLED : task.status();
            events.publishEvent(new StopTaskChanged(
                    ids.newId(),
                    now,
                    companyId,
                    task.orderId(),
                    task.orderPointId(),
                    task.id(),
                    trip.id(),
                    status.name(),
                    TripStatus.CANCELLED.name(),
                    null));
        }
        changes.recomputeStops(companyId, trip.id(), pending, now);
        store.markCancelled(companyId, trip.id(), trip.status() == TripStatus.IN_PROGRESS, now, actorId);

        loaded.forEach(order -> stranded.openForCancelledTrip(companyId, trip.id(), order.id(), now));

        var view = TripViews.detail(
                store, stopStore, store.findById(companyId, trip.id()).orElseThrow());
        // tài xế chỉ cần biết khi chuyến đã tới tay họ
        events.publishEvent(new TripCancelled(
                ids.newId(),
                now,
                companyId,
                trip.id(),
                trip.code(),
                trip.status().isWithDriver() ? trip.driverUserId() : null));
        Object after = loaded.isEmpty()
                ? view
                : new CancelledWithCargo(
                        view,
                        loaded.stream().map(StrandedOrders.LoadedOrder::id).toList());
        events.publishEvent(new AuditRecord(
                companyId, "TRIP_CANCELLED", "Trip", trip.id(), before, after, reasonCode, cmd.reasonNote()));
        return view;
    }

    /** Chỉ chuyến đang chạy, hoặc chuyến nhận hàng từ xe hỏng, mới có hàng trên xe. */
    private List<StrandedOrders.LoadedOrder> requireCargoAcknowledged(
            UUID companyId, TripStore.TripRow trip, List<String> acknowledged) {
        if (trip.status() != TripStatus.IN_PROGRESS && !store.isTransferTarget(companyId, trip.id())) {
            return List.of();
        }
        var loaded = stranded.loadedOrders(companyId, trip.id());
        if (!loaded.isEmpty() && !acknowledged.contains(CARGO_ON_BOARD)) {
            throw new BusinessRuleViolation(
                    ErrorCode.WARNINGS_NOT_ACKNOWLEDGED,
                    loaded.stream()
                            .map(o -> new FieldViolation(
                                    "orders",
                                    CARGO_ON_BOARD,
                                    "Đơn " + o.code() + " còn hàng trên xe; nên chuyển chuyến thay vì huỷ"))
                            .toList());
        }
        return loaded;
    }

    private String requireReason(UUID companyId, Command cmd) {
        var reason = settings.listActiveReasonCodes(companyId).stream()
                .filter(r -> GROUP.equals(r.groupCode()) && r.code().equals(cmd.reasonCode()))
                .findFirst()
                .orElseThrow(() -> invalidReason("Bắt buộc chọn lý do huỷ"));
        String note = cmd.reasonNote();
        if (reason.requiresNote() && (note == null || note.isBlank())) {
            throw invalidReason("Lý do này cần ghi chú");
        }
        return reason.code();
    }

    private static BusinessRuleViolation invalidReason(String message) {
        return new BusinessRuleViolation(
                ErrorCode.REASON_REQUIRED, List.of(new FieldViolation("reasonCode", "INVALID_REASON", message)));
    }
}
