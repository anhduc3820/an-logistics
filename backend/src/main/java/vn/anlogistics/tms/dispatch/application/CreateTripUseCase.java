package vn.anlogistics.tms.dispatch.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.dispatch.domain.TripKind;
import vn.anlogistics.tms.dispatch.domain.TripStatus;
import vn.anlogistics.tms.dispatch.infrastructure.TripStopStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CodeGenerator;
import vn.anlogistics.tms.shared.CodePrefix;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * Lõi DSP-01: tạo chuyến (xe công ty hoặc thuê ngoài, DSP-05) ở {@code DRAFT} từ các đơn ({@code POST /trips}). Chỉ lấy điểm chưa thuộc chuyến
 * nào; đơn cha đã tách, đơn huỷ hoặc đã kết thúc bị chặn (BR-03).
 */
@Component
public class CreateTripUseCase {

    public record Command(
            List<UUID> orderIds,
            @Nullable Instant plannedStartAt,
            @Nullable Instant plannedEndAt,
            TripKind kind,
            TripViews.@Nullable Outsource outsource) {

        public Command {
            orderIds = orderIds.stream().distinct().toList();
        }
    }

    private final CompanyContext context;
    private final TripStore store;
    private final TripStopStore stopStore;
    private final TripPlanning planning;
    private final CodeGenerator codes;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;
    private final OutsourceCheck outsourceCheck;

    CreateTripUseCase(
            CompanyContext context,
            TripStore store,
            TripStopStore stopStore,
            TripPlanning planning,
            CodeGenerator codes,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events,
            OutsourceCheck outsourceCheck) {
        this.outsourceCheck = outsourceCheck;
        this.context = context;
        this.store = store;
        this.stopStore = stopStore;
        this.planning = planning;
        this.codes = codes;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    @RequiresPermission(Permission.TRIP_DISPATCH)
    @Transactional
    public TripViews.TripDetailView handle(Command cmd) {
        UUID companyId = context.requireCompanyId();
        UUID actorId = context.currentActor().map(Actor::userId).orElseThrow();
        TripSupport.requireValidTimes(cmd.plannedStartAt(), cmd.plannedEndAt());
        if (cmd.orderIds().isEmpty()) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation("orderIds", "ORDER_NOT_ASSIGNABLE", "Chuyến phải có đơn")));
        }
        var carrier = outsourceCheck.require(companyId, cmd.kind(), cmd.outsource());
        var selection = planning.select(companyId, cmd.orderIds());

        Instant now = Instant.now(clock);
        var trip = new TripStore.TripRow(
                ids.newId(),
                companyId,
                selection.orders().getFirst().branchId(),
                codes.next(companyId, CodePrefix.CX),
                cmd.kind(),
                TripStatus.DRAFT,
                null,
                null,
                null,
                null,
                cmd.plannedStartAt(),
                cmd.plannedEndAt(),
                null,
                null,
                1,
                now,
                0);
        store.insertTrip(trip, actorId);
        if (carrier != null) {
            store.setCarrier(companyId, trip.id(), carrier);
        }

        planning.append(companyId, trip.id(), TripStatus.DRAFT, selection, 1, now, actorId);
        var view = TripViews.detail(store, stopStore, trip);
        events.publishEvent(new AuditRecord(companyId, "TRIP_CREATED", "Trip", trip.id(), null, view, null, null));
        return view;
    }
}
