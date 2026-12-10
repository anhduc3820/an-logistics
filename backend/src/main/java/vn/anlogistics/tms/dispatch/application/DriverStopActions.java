package vn.anlogistics.tms.dispatch.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.dispatch.DispatchApi.CompletedProofInput;
import vn.anlogistics.tms.dispatch.DispatchApi.DriverMilestoneOutcome;
import vn.anlogistics.tms.dispatch.DispatchApi.DriverTaskRequirements;
import vn.anlogistics.tms.dispatch.DispatchApi.IssueTarget;
import vn.anlogistics.tms.dispatch.DispatchApi.TaskResultInput;
import vn.anlogistics.tms.dispatch.domain.GeoDistance;
import vn.anlogistics.tms.dispatch.domain.HandledBy;
import vn.anlogistics.tms.dispatch.domain.StopMilestonePolicy;
import vn.anlogistics.tms.dispatch.domain.StopStatus;
import vn.anlogistics.tms.dispatch.domain.StopStatusCalculator;
import vn.anlogistics.tms.dispatch.domain.StopTaskStatus;
import vn.anlogistics.tms.dispatch.domain.TaskProofPolicy;
import vn.anlogistics.tms.dispatch.domain.TripStatus;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.fleet.FleetApi;
import vn.anlogistics.tms.order.OrderApi;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.dispatch.StopTaskChanged;
import vn.anlogistics.tms.shared.events.dispatch.StopTaskCompleted;
import vn.anlogistics.tms.shared.events.dispatch.TripStarted;

/**
 * Áp thao tác bắt đầu chuyến và mốc giờ tại điểm dừng của tài xế lên {@code dispatch}, chạy trong giao dịch của
 * {@code execution} (P11-T01; DRV-04, BR-10, BR-11, BR-14, Đ-29, Đ-39).
 */
@Component
class DriverStopActions {

    private final TripStore store;
    private final FleetApi fleet;
    private final OrderApi orders;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    DriverStopActions(
            TripStore store,
            FleetApi fleet,
            OrderApi orders,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events) {
        this.orders = orders;
        this.store = store;
        this.fleet = fleet;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    DriverMilestoneOutcome startTrip(
            UUID companyId, UUID driverUserId, UUID tripId, BigDecimal odometerStartKm, Instant at) {
        return withLockedTrip(companyId, driverUserId, tripId, (trip, current) -> {
            var decision = StopMilestonePolicy.decideStart(trip.status(), current);
            return switch (decision) {
                case StopMilestonePolicy.StartDecision.Conflict c -> DriverMilestoneOutcome.conflict();
                case StopMilestonePolicy.StartDecision.Apply apply -> {
                    Instant now = now();
                    var before = TripViews.detail(store, trip);
                    store.markStarted(companyId, tripId, odometerStartKm, at, now, driverUserId);
                    promoteEnRouteIfNeeded(companyId, tripId, TripStatus.IN_PROGRESS, now);

                    events.publishEvent(new TripStarted(
                            ids.newId(),
                            now,
                            companyId,
                            TripStarted.SCHEMA_VERSION,
                            trip.id(),
                            trip.code(),
                            trip.kind().name(),
                            trip.vehicleId(),
                            trip.trailerId(),
                            trip.driverId(),
                            trip.driverUserId(),
                            at,
                            odometerStartKm));

                    // Báo cho order chuyển các điểm đang hiệu lực sang IN_PROGRESS (tab 2 § Đơn, Đ-29)
                    for (var task : store.findTasks(companyId, tripId)) {
                        if (task.status() != StopTaskStatus.CANCELLED && task.status() != StopTaskStatus.TRANSFERRED) {
                            events.publishEvent(new StopTaskChanged(
                                    ids.newId(),
                                    now,
                                    companyId,
                                    task.orderId(),
                                    task.orderPointId(),
                                    task.id(),
                                    tripId,
                                    task.status().name(),
                                    TripStatus.IN_PROGRESS.name(),
                                    null));
                        }
                    }

                    var after = TripViews.detail(
                            store, store.findById(companyId, tripId).orElseThrow());
                    events.publishEvent(
                            new AuditRecord(companyId, "TRIP_STARTED", "Trip", tripId, before, after, null, null));
                    yield DriverMilestoneOutcome.applied(apply.outOfOrder(), false);
                }
            };
        });
    }

    DriverMilestoneOutcome arriveStop(
            UUID companyId,
            UUID driverUserId,
            UUID tripId,
            UUID stopId,
            @Nullable Double eventLat,
            @Nullable Double eventLon,
            int defaultGeofenceRadiusM,
            Instant at) {
        return withLockedTrip(companyId, driverUserId, tripId, (trip, current) -> {
            var stopOpt = store.findStop(companyId, tripId, stopId);
            if (stopOpt.isEmpty()) {
                return DriverMilestoneOutcome.rejected("STOP_NOT_FOUND");
            }
            var stop = stopOpt.get();
            boolean mismatch = GeoDistance.isGeofenceMismatch(
                    stop.lat(), stop.lng(), stop.geofenceRadiusM(), defaultGeofenceRadiusM, eventLat, eventLon);
            var decision = StopMilestonePolicy.onArrive(trip.status(), current, stop.toSnapshot(), at, mismatch);
            return applyMilestone(companyId, driverUserId, trip, stopId, decision, mismatch, false);
        });
    }

    DriverMilestoneOutcome startStopWork(
            UUID companyId, UUID driverUserId, UUID tripId, UUID stopId, String rawHandledBy, Instant at) {
        HandledBy handledBy = HandledBy.parse(rawHandledBy);
        if (handledBy == null) {
            return DriverMilestoneOutcome.rejected("HANDLED_BY_INVALID");
        }
        return withLockedTrip(companyId, driverUserId, tripId, (trip, current) -> {
            var stopOpt = store.findStop(companyId, tripId, stopId);
            if (stopOpt.isEmpty()) {
                return DriverMilestoneOutcome.rejected("STOP_NOT_FOUND");
            }
            var decision = StopMilestonePolicy.onWorkStart(
                    trip.status(), current, stopOpt.get().toSnapshot(), handledBy, at);
            return applyMilestone(companyId, driverUserId, trip, stopId, decision, false, false);
        });
    }

    DriverMilestoneOutcome departStop(UUID companyId, UUID driverUserId, UUID tripId, UUID stopId, Instant at) {
        return withLockedTrip(companyId, driverUserId, tripId, (trip, current) -> {
            var stopOpt = store.findStop(companyId, tripId, stopId);
            if (stopOpt.isEmpty()) {
                return DriverMilestoneOutcome.rejected("STOP_NOT_FOUND");
            }
            var decision = StopMilestonePolicy.onDepart(
                    trip.status(), current, stopOpt.get().toSnapshot(), at);
            return applyMilestone(companyId, driverUserId, trip, stopId, decision, false, true);
        });
    }

    DriverMilestoneOutcome skipStop(
            UUID companyId,
            UUID driverUserId,
            UUID tripId,
            UUID stopId,
            String reasonCode,
            @Nullable String note,
            Instant at) {
        return withLockedTrip(companyId, driverUserId, tripId, (trip, current) -> {
            var stopOpt = store.findStop(companyId, tripId, stopId);
            if (stopOpt.isEmpty()) {
                return DriverMilestoneOutcome.rejected("STOP_NOT_FOUND");
            }
            var before = TripViews.detail(store, trip);
            var decision = StopMilestonePolicy.onSkip(
                    trip.status(), current, stopOpt.get().toSnapshot(), reasonCode, at);
            var outcome = applyMilestone(companyId, driverUserId, trip, stopId, decision, false, true);
            if (outcome.result() == vn.anlogistics.tms.dispatch.DispatchApi.DriverActionResult.APPLIED) {
                var after = TripViews.detail(
                        store, store.findById(companyId, tripId).orElseThrow());
                events.publishEvent(
                        new AuditRecord(companyId, "STOP_SKIPPED", "Trip", tripId, before, after, reasonCode, note));
            }
            return outcome;
        });
    }

    DriverMilestoneOutcome reorderStops(
            UUID companyId,
            UUID driverUserId,
            UUID tripId,
            List<UUID> stopIds,
            String reasonCode,
            @Nullable String note,
            Instant at) {
        return withLockedTrip(companyId, driverUserId, tripId, (trip, current) -> {
            var stops = store.findStops(companyId, tripId);
            var ordered = stops.stream()
                    .map(s -> new StopMilestonePolicy.OrderedStop(
                            s.id(), s.seq(), s.actualSeq(), s.status(), s.arrivedAt(), s.departedAt()))
                    .toList();
            var decision = StopMilestonePolicy.decideReorder(trip.status(), current, ordered, stopIds);
            return switch (decision) {
                case StopMilestonePolicy.ReorderDecision.Rejected r -> DriverMilestoneOutcome.rejected(r.reasonCode());
                case StopMilestonePolicy.ReorderDecision.Conflict c -> DriverMilestoneOutcome.conflict();
                case StopMilestonePolicy.ReorderDecision.Apply apply -> {
                    Instant now = now();
                    var before = TripViews.detail(store, trip);
                    var activeIds = apply.orderedActiveStopIds();
                    for (int i = 0; i < activeIds.size(); i++) {
                        store.updateStopActualSeq(companyId, activeIds.get(i), i + 1, now, driverUserId);
                    }
                    // Nếu có điểm EN_ROUTE chưa đến cổng mà không còn đứng đầu sau khi đổi thứ tự thì trả về PENDING
                    // trước khi chọn EN_ROUTE mới
                    for (var s : store.findStops(companyId, tripId)) {
                        if (s.status() == StopStatus.EN_ROUTE && s.arrivedAt() == null) {
                            store.updateStopStatus(companyId, s.id(), StopStatus.PENDING, now);
                        }
                    }
                    promoteEnRouteIfNeeded(companyId, tripId, trip.status(), now);
                    store.touchProgress(companyId, tripId, now, driverUserId);

                    var after = TripViews.detail(
                            store, store.findById(companyId, tripId).orElseThrow());
                    events.publishEvent(new AuditRecord(
                            companyId, "STOPS_REORDERED", "Trip", tripId, before, after, reasonCode, note));
                    yield DriverMilestoneOutcome.applied(apply.outOfOrder(), false);
                }
            };
        });
    }

    Optional<DriverTaskRequirements> findTaskRequirements(
            UUID companyId, UUID driverUserId, UUID tripId, UUID stopId, UUID stopTaskId) {
        var tripOpt = store.findById(companyId, tripId);
        if (tripOpt.isEmpty()) {
            return Optional.empty();
        }
        var trip = tripOpt.get();
        if (!driverUserId.equals(trip.driverUserId()) && !wasAssigned(companyId, tripId, driverUserId)) {
            return Optional.empty();
        }
        return store.findTasks(companyId, tripId).stream()
                .filter(t -> t.id().equals(stopTaskId) && t.stopId().equals(stopId))
                .findFirst()
                .map(t -> new DriverTaskRequirements(
                        t.proof().requiredPhotos(),
                        t.proof().signatureRequired(),
                        t.proof().documentPhotoRequired(),
                        t.proof().recipientNameRequired()));
    }

    DriverMilestoneOutcome completeTask(
            UUID companyId,
            UUID driverUserId,
            UUID tripId,
            UUID stopId,
            UUID stopTaskId,
            @Nullable String recipientName,
            boolean paperworkCollected,
            List<CompletedProofInput> proofs,
            boolean backfilled,
            Instant at) {
        return withLockedTrip(companyId, driverUserId, tripId, (trip, current) -> {
            var stopOpt = store.findStop(companyId, tripId, stopId);
            if (stopOpt.isEmpty()) {
                return DriverMilestoneOutcome.rejected("STOP_NOT_FOUND");
            }
            var tasks = store.findTasks(companyId, tripId);
            var taskOpt = tasks.stream()
                    .filter(t -> t.id().equals(stopTaskId) && t.stopId().equals(stopId))
                    .findFirst();
            if (taskOpt.isEmpty()) {
                return DriverMilestoneOutcome.rejected("STOP_TASK_NOT_FOUND");
            }
            var stop = stopOpt.get();
            var task = taskOpt.get();

            if (!current
                    || (trip.status() != TripStatus.IN_PROGRESS && trip.status() != TripStatus.ACCEPTED)
                    || stop.status() == StopStatus.CANCELLED
                    || stop.status() == StopStatus.TRANSFERRED
                    || task.status() != StopTaskStatus.PENDING) {
                return DriverMilestoneOutcome.conflict();
            }

            int photoCount =
                    (int) proofs.stream().filter(p -> "PHOTO".equals(p.kind())).count();
            boolean hasSignature = proofs.stream().anyMatch(p -> "SIGNATURE".equals(p.kind()));
            int docPhotoCount = (int) proofs.stream()
                    .filter(p -> "DOCUMENT_PHOTO".equals(p.kind()))
                    .count();
            String proofError =
                    TaskProofPolicy.validate(task.proof(), photoCount, hasSignature, docPhotoCount, recipientName);
            if (proofError != null) {
                return DriverMilestoneOutcome.rejected(proofError);
            }

            boolean outOfOrder = trip.status() != TripStatus.IN_PROGRESS || stop.status() != StopStatus.IN_SERVICE;
            finishTask(
                    new Finish(
                            companyId,
                            driverUserId,
                            trip,
                            stop,
                            task,
                            StopTaskStatus.DONE,
                            null,
                            recipientName,
                            paperworkCollected,
                            proofs,
                            backfilled,
                            at),
                    "TASK_COMPLETED");
            return DriverMilestoneOutcome.applied(outOfOrder, false);
        });
    }

    Optional<IssueTarget> findIssueTarget(
            UUID companyId, UUID driverUserId, UUID tripId, UUID stopId, UUID stopTaskId) {
        var tripOpt = store.findById(companyId, tripId);
        if (tripOpt.isEmpty()
                || (!driverUserId.equals(tripOpt.get().driverUserId())
                        && !wasAssigned(companyId, tripId, driverUserId))) {
            return Optional.empty();
        }
        return store.findTasks(companyId, tripId).stream()
                .filter(t -> t.id().equals(stopTaskId) && t.stopId().equals(stopId))
                .findFirst()
                .map(t -> new IssueTarget(
                        t.orderId(),
                        taskType(companyId, t),
                        t.status().name(),
                        new DriverTaskRequirements(
                                t.proof().requiredPhotos(),
                                t.proof().signatureRequired(),
                                t.proof().documentPhotoRequired(),
                                t.proof().recipientNameRequired())));
    }

    private @Nullable String taskType(UUID companyId, TripStore.TaskRow task) {
        return orders.dispatchViews(companyId, List.of(task.orderId())).stream()
                .flatMap(o -> Stream.concat(o.points().stream(), o.earlierPoints().stream()))
                .filter(p -> p.id().equals(task.orderPointId()))
                .map(OrderApi.DispatchPoint::type)
                .findFirst()
                .orElse(null);
    }

    DriverMilestoneOutcome closeTaskWithResult(TaskResultInput input) {
        UUID companyId = input.companyId();
        UUID tripId = input.tripId();
        return withLockedTrip(companyId, input.driverUserId(), tripId, (trip, current) -> {
            var stopOpt = store.findStop(companyId, tripId, input.stopId());
            if (stopOpt.isEmpty()) {
                return DriverMilestoneOutcome.rejected("STOP_NOT_FOUND");
            }
            var taskOpt = store.findTasks(companyId, tripId).stream()
                    .filter(t -> t.id().equals(input.stopTaskId()) && t.stopId().equals(input.stopId()))
                    .findFirst();
            if (taskOpt.isEmpty()) {
                return DriverMilestoneOutcome.rejected("STOP_TASK_NOT_FOUND");
            }
            var stop = stopOpt.get();
            var task = taskOpt.get();
            var result = StopTaskStatus.valueOf(input.status());

            if (!current
                    || (trip.status() != TripStatus.IN_PROGRESS && trip.status() != TripStatus.ACCEPTED)
                    || stop.status() == StopStatus.CANCELLED
                    || stop.status() == StopStatus.TRANSFERRED) {
                return DriverMilestoneOutcome.conflict();
            }
            // ngoại lệ thứ hai trên cùng việc: chỉ ghi nhận, việc đã đóng
            if (result == StopTaskStatus.DONE_WITH_ISSUES
                    && task.status() == StopTaskStatus.DONE_WITH_ISSUES
                    && stop.departedAt() == null) {
                return DriverMilestoneOutcome.applied(false, false);
            }
            if (task.status() != StopTaskStatus.PENDING) {
                return DriverMilestoneOutcome.conflict();
            }

            boolean expectedStop = stop.status() == StopStatus.IN_SERVICE
                    || (result == StopTaskStatus.FAILED && stop.status() == StopStatus.ARRIVED);
            boolean outOfOrder = trip.status() != TripStatus.IN_PROGRESS || !expectedStop;
            finishTask(
                    new Finish(
                            companyId,
                            input.driverUserId(),
                            trip,
                            stop,
                            task,
                            result,
                            input.failureParty(),
                            input.recipientName(),
                            input.paperworkCollected(),
                            input.proofs(),
                            false,
                            input.at()),
                    result == StopTaskStatus.FAILED ? "TASK_FAILED" : "TASK_ISSUE_REPORTED");
            return DriverMilestoneOutcome.applied(outOfOrder, false);
        });
    }

    private record Finish(
            UUID companyId,
            UUID driverUserId,
            TripStore.TripRow trip,
            TripStore.StopRow stop,
            TripStore.TaskRow task,
            StopTaskStatus status,
            @Nullable String failureParty,
            @Nullable String recipientName,
            boolean paperworkCollected,
            List<CompletedProofInput> proofs,
            boolean backfilled,
            Instant at) {}

    /** Đóng một việc đang chờ: trạng thái điểm, điểm kế tiếp, sự kiện cho nơi nhận và nhật ký. */
    private void finishTask(Finish f, String auditAction) {
        UUID companyId = f.companyId();
        var trip = f.trip();
        UUID tripId = trip.id();
        var stop = f.stop();
        var task = f.task();
        Instant now = now();
        var before = TripViews.detail(store, trip);

        store.completeTask(
                companyId, task.id(), f.status(), f.recipientName(), f.backfilled(), f.at(), now, f.driverUserId());

        var stopTasksAfter = store.findTasks(companyId, tripId).stream()
                .filter(t -> t.stopId().equals(stop.id()))
                .toList();
        var updatedStopTasks =
                stopTasksAfter.stream().map(TripStore.TaskRow::status).toList();
        // giao thất bại khi mới đến: không tự đẩy điểm sang IN_SERVICE, tài xế còn bấm bắt đầu làm việc khác
        boolean keepStatus = StopMilestonePolicy.isTerminalWorkStatus(stop.status())
                || (f.status() == StopTaskStatus.FAILED && stop.status() == StopStatus.ARRIVED);
        StopStatus baseStopStatus = keepStatus ? stop.status() : StopStatus.IN_SERVICE;
        StopStatus nextStopStatus = StopStatusCalculator.compute(baseStopStatus, updatedStopTasks);
        Instant latestTaskDoneAt = stopTasksAfter.stream()
                .map(TripStore.TaskRow::completedAt)
                .filter(java.util.Objects::nonNull)
                .max(Instant::compareTo)
                .orElse(f.at());
        Instant nextDoneAt = StopMilestonePolicy.isTerminalWorkStatus(nextStopStatus) ? latestTaskDoneAt : null;
        var updatedSnap = stop.toSnapshot().withStatusAndDoneAt(nextStopStatus, nextDoneAt);
        store.updateStopSnapshot(companyId, stop.id(), updatedSnap, now, f.driverUserId());
        if (updatedSnap.departedAt() != null && StopMilestonePolicy.isTerminalWorkStatus(nextStopStatus)) {
            promoteEnRouteIfNeeded(companyId, tripId, trip.status(), now);
        }
        store.touchProgress(companyId, tripId, now, f.driverUserId());

        events.publishEvent(new StopTaskChanged(
                ids.newId(),
                now,
                companyId,
                task.orderId(),
                task.orderPointId(),
                task.id(),
                tripId,
                f.status().name(),
                trip.status().name(),
                f.failureParty()));

        var eventProofs = f.proofs().stream()
                .map(p -> new StopTaskCompleted.ProofItem(p.proofId(), p.kind(), p.s3Key()))
                .toList();
        events.publishEvent(new StopTaskCompleted(
                ids.newId(),
                now,
                companyId,
                StopTaskCompleted.SCHEMA_VERSION,
                tripId,
                stop.id(),
                task.id(),
                task.orderId(),
                task.orderPointId(),
                trip.driverId(),
                f.status().name(),
                updatedSnap.arrivedAt(),
                updatedSnap.workStartedAt(),
                f.at(),
                updatedSnap.departedAt(),
                f.recipientName(),
                eventProofs,
                f.paperworkCollected(),
                f.backfilled()));

        var after = TripViews.detail(store, store.findById(companyId, tripId).orElseThrow());
        events.publishEvent(new AuditRecord(companyId, auditAction, "Trip", tripId, before, after, null, null));
    }

    private DriverMilestoneOutcome applyMilestone(
            UUID companyId,
            UUID driverUserId,
            TripStore.TripRow trip,
            UUID stopId,
            StopMilestonePolicy.MilestoneDecision decision,
            boolean geofenceMismatch,
            boolean checkEnRoute) {
        return switch (decision) {
            case StopMilestonePolicy.MilestoneDecision.Conflict c -> DriverMilestoneOutcome.conflict();
            case StopMilestonePolicy.MilestoneDecision.Apply apply -> {
                Instant now = now();
                store.updateStopSnapshot(companyId, stopId, apply.updated(), now, driverUserId);
                if (checkEnRoute) {
                    promoteEnRouteIfNeeded(companyId, trip.id(), trip.status(), now);
                }
                store.touchProgress(companyId, trip.id(), now, driverUserId);
                yield DriverMilestoneOutcome.applied(apply.outOfOrder(), geofenceMismatch);
            }
        };
    }

    void promoteEnRouteIfNeeded(UUID companyId, UUID tripId, TripStatus tripStatus, Instant now) {
        var ordered = store.findStops(companyId, tripId).stream()
                .map(s -> new StopMilestonePolicy.OrderedStop(
                        s.id(), s.seq(), s.actualSeq(), s.status(), s.arrivedAt(), s.departedAt()))
                .toList();
        StopMilestonePolicy.nextEnRouteStopId(tripStatus, ordered)
                .ifPresent(nextId -> store.updateStopStatus(companyId, nextId, StopStatus.EN_ROUTE, now));
    }

    @FunctionalInterface
    interface LockedTripCallback {
        DriverMilestoneOutcome run(TripStore.TripRow trip, boolean currentDriver);
    }

    DriverMilestoneOutcome withLockedTrip(UUID companyId, UUID driverUserId, UUID tripId, LockedTripCallback callback) {
        var found = store.findByIdForUpdate(companyId, tripId);
        if (found.isEmpty()) {
            return DriverMilestoneOutcome.notAssigned();
        }
        var trip = found.get();
        boolean current = driverUserId.equals(trip.driverUserId());
        if (!current && !wasAssigned(companyId, tripId, driverUserId)) {
            return DriverMilestoneOutcome.notAssigned();
        }
        return callback.run(trip, current);
    }

    private boolean wasAssigned(UUID companyId, UUID tripId, UUID driverUserId) {
        return store.assignedDriverIds(companyId, tripId).stream()
                .anyMatch(id -> fleet.findDriver(companyId, id)
                        .map(d -> d.userId().equals(driverUserId))
                        .orElse(false));
    }

    private Instant now() {
        return Instant.now(clock);
    }
}
