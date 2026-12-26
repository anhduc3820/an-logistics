package vn.anlogistics.tms.dispatch.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.dispatch.DispatchApi.CompletedProofInput;
import vn.anlogistics.tms.dispatch.DispatchApi.DriverMilestoneOutcome;
import vn.anlogistics.tms.dispatch.DispatchApi.DriverTaskRequirements;
import vn.anlogistics.tms.dispatch.DispatchApi.IssueTarget;
import vn.anlogistics.tms.dispatch.DispatchApi.Performer;
import vn.anlogistics.tms.dispatch.DispatchApi.TaskResultInput;
import vn.anlogistics.tms.dispatch.domain.FailedPickupPolicy;
import vn.anlogistics.tms.dispatch.domain.GeoDistance;
import vn.anlogistics.tms.dispatch.domain.HandledBy;
import vn.anlogistics.tms.dispatch.domain.StopMilestonePolicy;
import vn.anlogistics.tms.dispatch.domain.StopStatus;
import vn.anlogistics.tms.dispatch.domain.StopStatusCalculator;
import vn.anlogistics.tms.dispatch.domain.StopTaskStatus;
import vn.anlogistics.tms.dispatch.domain.TaskProofPolicy;
import vn.anlogistics.tms.dispatch.domain.Trip;
import vn.anlogistics.tms.dispatch.domain.TripStatus;
import vn.anlogistics.tms.dispatch.domain.TripTransition;
import vn.anlogistics.tms.dispatch.infrastructure.TripAssignmentStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStopStore;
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
    private final TripStopStore stopStore;
    private final TripAssignmentStore assignments;
    private final FleetApi fleet;
    private final OrderApi orders;
    private final TripOrderChanges changes;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    DriverStopActions(
            TripStore store,
            TripStopStore stopStore,
            TripAssignmentStore assignments,
            FleetApi fleet,
            OrderApi orders,
            TripOrderChanges changes,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events) {
        this.orders = orders;
        this.changes = changes;
        this.store = store;
        this.stopStore = stopStore;
        this.assignments = assignments;
        this.fleet = fleet;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    DriverMilestoneOutcome startTrip(
            UUID companyId, Performer performer, UUID tripId, @Nullable BigDecimal odometerStartKm, Instant at) {
        return withLockedTrip(companyId, performer, tripId, (trip, current) -> {
            var decision = StopMilestonePolicy.decideStart(trip.status(), current);
            return switch (decision) {
                case StopMilestonePolicy.StartDecision.Conflict c -> DriverMilestoneOutcome.conflict();
                case StopMilestonePolicy.StartDecision.Apply apply -> {
                    Trip.apply(
                            trip.status(),
                            trip.kind(),
                            apply.outOfOrder() ? new TripTransition.StartWithoutAccept() : new TripTransition.Start());
                    Instant now = now();
                    var before = TripViews.detail(store, stopStore, trip);
                    store.markStarted(companyId, tripId, odometerStartKm, at, now, performer.userId());
                    promoteEnRouteIfNeeded(companyId, tripId, TripStatus.IN_PROGRESS, now);

                    publishStarted(trip, odometerStartKm, at, now);

                    var after = TripViews.detail(
                            store, stopStore, store.findById(companyId, tripId).orElseThrow());
                    events.publishEvent(
                            new AuditRecord(companyId, "TRIP_STARTED", "Trip", tripId, before, after, null, null));
                    yield DriverMilestoneOutcome.applied(apply.outOfOrder(), false);
                }
            };
        });
    }

    /** Chuyến vừa chạy: báo {@code tracking}, {@code order}; dùng cho cả chuyến thuê ngoài (không có tài xế). */
    void publishStarted(TripStore.TripRow trip, @Nullable BigDecimal odometerStartKm, Instant at, Instant now) {
        UUID companyId = trip.companyId();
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
        for (var task : stopStore.findTasks(companyId, trip.id())) {
            if (task.status() != StopTaskStatus.CANCELLED && task.status() != StopTaskStatus.TRANSFERRED) {
                events.publishEvent(new StopTaskChanged(
                        ids.newId(),
                        now,
                        companyId,
                        task.orderId(),
                        task.orderPointId(),
                        task.id(),
                        trip.id(),
                        task.status().name(),
                        TripStatus.IN_PROGRESS.name(),
                        null));
            }
        }
    }

    DriverMilestoneOutcome arriveStop(
            UUID companyId,
            Performer performer,
            UUID tripId,
            UUID stopId,
            @Nullable Double eventLat,
            @Nullable Double eventLon,
            int defaultGeofenceRadiusM,
            Instant at) {
        return withLockedTrip(companyId, performer, tripId, (trip, current) -> {
            var stopOpt = stopStore.findStop(companyId, tripId, stopId);
            if (stopOpt.isEmpty()) {
                return DriverMilestoneOutcome.rejected("STOP_NOT_FOUND");
            }
            var stop = stopOpt.get();
            boolean mismatch = GeoDistance.isGeofenceMismatch(
                    stop.lat(), stop.lng(), stop.geofenceRadiusM(), defaultGeofenceRadiusM, eventLat, eventLon);
            var decision = StopMilestonePolicy.onArrive(trip.status(), current, stop.toSnapshot(), at, mismatch);
            return applyMilestone(companyId, performer, trip, stopId, decision, mismatch, false);
        });
    }

    DriverMilestoneOutcome startStopWork(
            UUID companyId, Performer performer, UUID tripId, UUID stopId, String rawHandledBy, Instant at) {
        HandledBy handledBy = HandledBy.parse(rawHandledBy);
        if (handledBy == null) {
            return DriverMilestoneOutcome.rejected("HANDLED_BY_INVALID");
        }
        return withLockedTrip(companyId, performer, tripId, (trip, current) -> {
            var stopOpt = stopStore.findStop(companyId, tripId, stopId);
            if (stopOpt.isEmpty()) {
                return DriverMilestoneOutcome.rejected("STOP_NOT_FOUND");
            }
            var decision = StopMilestonePolicy.onWorkStart(
                    trip.status(), current, stopOpt.get().toSnapshot(), handledBy, at);
            return applyMilestone(companyId, performer, trip, stopId, decision, false, false);
        });
    }

    DriverMilestoneOutcome departStop(UUID companyId, Performer performer, UUID tripId, UUID stopId, Instant at) {
        return withLockedTrip(companyId, performer, tripId, (trip, current) -> {
            var stopOpt = stopStore.findStop(companyId, tripId, stopId);
            if (stopOpt.isEmpty()) {
                return DriverMilestoneOutcome.rejected("STOP_NOT_FOUND");
            }
            var decision = StopMilestonePolicy.onDepart(
                    trip.status(), current, stopOpt.get().toSnapshot(), at);
            return applyMilestone(companyId, performer, trip, stopId, decision, false, true);
        });
    }

    DriverMilestoneOutcome skipStop(
            UUID companyId,
            Performer performer,
            UUID tripId,
            UUID stopId,
            String reasonCode,
            @Nullable String note,
            Instant at) {
        return withLockedTrip(companyId, performer, tripId, (trip, current) -> {
            var stopOpt = stopStore.findStop(companyId, tripId, stopId);
            if (stopOpt.isEmpty()) {
                return DriverMilestoneOutcome.rejected("STOP_NOT_FOUND");
            }
            var before = TripViews.detail(store, stopStore, trip);
            var decision = StopMilestonePolicy.onSkip(
                    trip.status(), current, stopOpt.get().toSnapshot(), reasonCode, at);
            var outcome = applyMilestone(companyId, performer, trip, stopId, decision, false, true);
            if (outcome.result() == vn.anlogistics.tms.dispatch.DispatchApi.DriverActionResult.APPLIED) {
                var after = TripViews.detail(
                        store, stopStore, store.findById(companyId, tripId).orElseThrow());
                events.publishEvent(
                        new AuditRecord(companyId, "STOP_SKIPPED", "Trip", tripId, before, after, reasonCode, note));
            }
            return outcome;
        });
    }

    DriverMilestoneOutcome reorderStops(
            UUID companyId,
            Performer performer,
            UUID tripId,
            List<UUID> stopIds,
            String reasonCode,
            @Nullable String note,
            Instant at) {
        return withLockedTrip(companyId, performer, tripId, (trip, current) -> {
            var stops = stopStore.findStops(companyId, tripId);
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
                    var before = TripViews.detail(store, stopStore, trip);
                    var activeIds = apply.orderedActiveStopIds();
                    for (int i = 0; i < activeIds.size(); i++) {
                        stopStore.updateStopActualSeq(companyId, activeIds.get(i), i + 1, now, performer.userId());
                    }
                    // Nếu có điểm EN_ROUTE chưa đến cổng mà không còn đứng đầu sau khi đổi thứ tự thì trả về PENDING
                    // trước khi chọn EN_ROUTE mới
                    for (var s : stopStore.findStops(companyId, tripId)) {
                        if (s.status() == StopStatus.EN_ROUTE && s.arrivedAt() == null) {
                            stopStore.updateStopStatus(companyId, s.id(), StopStatus.PENDING, now);
                        }
                    }
                    promoteEnRouteIfNeeded(companyId, tripId, trip.status(), now);
                    store.touchProgress(companyId, tripId, now, performer.userId());
                    events.publishEvent(new TripPlanTouched(companyId, tripId));

                    var after = TripViews.detail(
                            store, stopStore, store.findById(companyId, tripId).orElseThrow());
                    events.publishEvent(new AuditRecord(
                            companyId, "STOPS_REORDERED", "Trip", tripId, before, after, reasonCode, note));
                    yield DriverMilestoneOutcome.applied(apply.outOfOrder(), false);
                }
            };
        });
    }

    Optional<DriverTaskRequirements> findTaskRequirements(
            UUID companyId, Performer performer, UUID tripId, UUID stopId, UUID stopTaskId) {
        var tripOpt = store.findById(companyId, tripId);
        if (tripOpt.isEmpty() || !mayAct(tripOpt.get(), performer)) {
            return Optional.empty();
        }
        return stopStore.findTasks(companyId, tripId).stream()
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
            Performer performer,
            UUID tripId,
            UUID stopId,
            UUID stopTaskId,
            @Nullable String recipientName,
            @Nullable Integer palletsDelivered,
            @Nullable Integer palletsReturned,
            boolean paperworkCollected,
            List<CompletedProofInput> proofs,
            Instant at) {
        return withLockedTrip(companyId, performer, tripId, (trip, current) -> {
            var stopOpt = stopStore.findStop(companyId, tripId, stopId);
            if (stopOpt.isEmpty()) {
                return DriverMilestoneOutcome.rejected("STOP_NOT_FOUND");
            }
            var tasks = stopStore.findTasks(companyId, tripId);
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
            // nhập bù: ảnh chứng từ của lô thay bằng chứng, vẫn cần tên người nhận khi khách yêu cầu (Đ-42)
            String proofError = performer instanceof Performer.Office
                    ? TaskProofPolicy.validateBackfill(task.proof(), recipientName)
                    : TaskProofPolicy.validate(task.proof(), photoCount, hasSignature, docPhotoCount, recipientName);
            if (proofError == null) {
                proofError = TaskProofPolicy.validatePallets(task.proof(), palletsDelivered, palletsReturned);
            }
            if (proofError != null) {
                return DriverMilestoneOutcome.rejected(proofError);
            }

            boolean outOfOrder = trip.status() != TripStatus.IN_PROGRESS || stop.status() != StopStatus.IN_SERVICE;
            finishTask(
                    new Finish(
                            companyId,
                            performer,
                            trip,
                            stop,
                            task,
                            StopTaskStatus.DONE,
                            null,
                            recipientName,
                            palletsDelivered,
                            palletsReturned,
                            paperworkCollected,
                            proofs,
                            at),
                    "TASK_COMPLETED");
            return DriverMilestoneOutcome.applied(outOfOrder, false);
        });
    }

    Optional<IssueTarget> findIssueTarget(
            UUID companyId, Performer performer, UUID tripId, UUID stopId, UUID stopTaskId) {
        var tripOpt = store.findById(companyId, tripId);
        if (tripOpt.isEmpty() || !mayAct(tripOpt.get(), performer)) {
            return Optional.empty();
        }
        return stopStore.findTasks(companyId, tripId).stream()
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
        return withLockedTrip(companyId, input.performer(), tripId, (trip, current) -> {
            var stopOpt = stopStore.findStop(companyId, tripId, input.stopId());
            if (stopOpt.isEmpty()) {
                return DriverMilestoneOutcome.rejected("STOP_NOT_FOUND");
            }
            var taskOpt = stopStore.findTasks(companyId, tripId).stream()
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
            boolean closedPickup = task.status() == StopTaskStatus.FAILED && "PICKUP".equals(taskType(companyId, task));
            if (result == StopTaskStatus.DONE_WITH_ISSUES
                    && (task.status() == StopTaskStatus.DONE_WITH_ISSUES || closedPickup)
                    && stop.departedAt() == null) {
                return DriverMilestoneOutcome.applied(false, false);
            }
            if (task.status() != StopTaskStatus.PENDING) {
                return DriverMilestoneOutcome.conflict();
            }

            if (result == StopTaskStatus.DONE_WITH_ISSUES) {
                String palletError = TaskProofPolicy.validatePallets(
                        task.proof(), input.palletsDelivered(), input.palletsReturned());
                if (palletError != null) {
                    return DriverMilestoneOutcome.rejected(palletError);
                }
            }

            boolean expectedStop = stop.status() == StopStatus.IN_SERVICE
                    || (result == StopTaskStatus.FAILED && stop.status() == StopStatus.ARRIVED);
            boolean outOfOrder = trip.status() != TripStatus.IN_PROGRESS || !expectedStop;
            finishTask(
                    new Finish(
                            companyId,
                            input.performer(),
                            trip,
                            stop,
                            task,
                            result,
                            input.failureParty(),
                            input.recipientName(),
                            result == StopTaskStatus.FAILED ? null : input.palletsDelivered(),
                            result == StopTaskStatus.FAILED ? null : input.palletsReturned(),
                            input.paperworkCollected(),
                            input.proofs(),
                            input.at()),
                    result == StopTaskStatus.FAILED ? "TASK_FAILED" : "TASK_ISSUE_REPORTED");
            if (result == StopTaskStatus.FAILED) {
                releaseDeliveriesWithoutGoods(companyId, trip, stop, task.orderId());
            }
            return DriverMilestoneOutcome.applied(outOfOrder, false);
        });
    }

    /** Đ-63 (DEC-08): đơn không lấy được hàng thì việc giao rời chuyến, chờ hẹn lại điểm lấy. */
    private void releaseDeliveriesWithoutGoods(
            UUID companyId, TripStore.TripRow trip, TripStore.StopRow stop, UUID orderId) {
        var pickupPoints = orders.dispatchViews(companyId, List.of(orderId)).stream()
                .flatMap(o -> Stream.concat(o.points().stream(), o.earlierPoints().stream()))
                .filter(p -> p.type().equals("PICKUP"))
                .map(OrderApi.DispatchPoint::id)
                .collect(Collectors.toSet());
        var pickups = stopStore.findOrderTasks(companyId, orderId).stream()
                .filter(t -> pickupPoints.contains(t.task().orderPointId()))
                .collect(Collectors.partitioningBy(
                        t -> t.tripId().equals(trip.id()),
                        Collectors.mapping(t -> t.task().status(), Collectors.toList())));
        if (!FailedPickupPolicy.nothingToDeliver(pickups.get(true), pickups.get(false))) {
            return;
        }
        Instant now = now();
        changes.applyToTrip(companyId, trip.id(), orderId, t -> !pickupPoints.contains(t.orderPointId()), now);
        if (stop.departedAt() != null) {
            // xe đã rời điểm lấy: điểm kế tiếp có thể là điểm giao vừa rút
            promoteEnRouteIfNeeded(companyId, trip.id(), trip.status(), now);
        }
    }

    private record Finish(
            UUID companyId,
            Performer performer,
            TripStore.TripRow trip,
            TripStore.StopRow stop,
            TripStore.TaskRow task,
            StopTaskStatus status,
            @Nullable String failureParty,
            @Nullable String recipientName,
            @Nullable Integer palletsDelivered,
            @Nullable Integer palletsReturned,
            boolean paperworkCollected,
            List<CompletedProofInput> proofs,
            Instant at) {

        boolean backfilled() {
            return performer instanceof Performer.Office;
        }
    }

    /** Đóng một việc đang chờ: trạng thái điểm, điểm kế tiếp, sự kiện cho nơi nhận và nhật ký. */
    private void finishTask(Finish f, String auditAction) {
        UUID companyId = f.companyId();
        var trip = f.trip();
        UUID tripId = trip.id();
        var stop = f.stop();
        var task = f.task();
        Instant now = now();
        var before = TripViews.detail(store, stopStore, trip);

        stopStore.completeTask(
                companyId,
                task.id(),
                f.status(),
                f.recipientName(),
                f.palletsDelivered(),
                f.palletsReturned(),
                f.backfilled(),
                f.at(),
                now,
                f.performer().userId());

        var stopTasksAfter = stopStore.findTasks(companyId, tripId).stream()
                .filter(t -> t.stopId().equals(stop.id()))
                .toList();
        if (f.backfilled()) {
            stopStore.markStopBackfilled(companyId, stop.id());
        }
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
        stopStore.updateStopSnapshot(
                companyId, stop.id(), updatedSnap, now, f.performer().userId());
        if (updatedSnap.departedAt() != null && StopMilestonePolicy.isTerminalWorkStatus(nextStopStatus)) {
            promoteEnRouteIfNeeded(companyId, tripId, trip.status(), now);
        }
        store.touchProgress(companyId, tripId, now, f.performer().userId());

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
                f.backfilled(),
                f.palletsDelivered(),
                f.palletsReturned()));

        var after = TripViews.detail(
                store, stopStore, store.findById(companyId, tripId).orElseThrow());
        events.publishEvent(new AuditRecord(companyId, auditAction, "Trip", tripId, before, after, null, null));
    }

    private DriverMilestoneOutcome applyMilestone(
            UUID companyId,
            Performer performer,
            TripStore.TripRow trip,
            UUID stopId,
            StopMilestonePolicy.MilestoneDecision decision,
            boolean geofenceMismatch,
            boolean checkEnRoute) {
        return switch (decision) {
            case StopMilestonePolicy.MilestoneDecision.Conflict c -> DriverMilestoneOutcome.conflict();
            case StopMilestonePolicy.MilestoneDecision.Apply apply -> {
                Instant now = now();
                stopStore.updateStopSnapshot(companyId, stopId, apply.updated(), now, performer.userId());
                if (performer instanceof Performer.Office) {
                    stopStore.markStopBackfilled(companyId, stopId);
                }
                if (checkEnRoute) {
                    promoteEnRouteIfNeeded(companyId, trip.id(), trip.status(), now);
                }
                store.touchProgress(companyId, trip.id(), now, performer.userId());
                yield DriverMilestoneOutcome.applied(apply.outOfOrder(), geofenceMismatch);
            }
        };
    }

    void promoteEnRouteIfNeeded(UUID companyId, UUID tripId, TripStatus tripStatus, Instant now) {
        var ordered = stopStore.findStops(companyId, tripId).stream()
                .map(s -> new StopMilestonePolicy.OrderedStop(
                        s.id(), s.seq(), s.actualSeq(), s.status(), s.arrivedAt(), s.departedAt()))
                .toList();
        StopMilestonePolicy.nextEnRouteStopId(tripStatus, ordered)
                .ifPresent(nextId -> stopStore.updateStopStatus(companyId, nextId, StopStatus.EN_ROUTE, now));
    }

    @FunctionalInterface
    interface LockedTripCallback {
        DriverMilestoneOutcome run(TripStore.TripRow trip, boolean currentDriver);
    }

    DriverMilestoneOutcome withLockedTrip(
            UUID companyId, Performer performer, UUID tripId, LockedTripCallback callback) {
        var found = store.findByIdForUpdate(companyId, tripId);
        if (found.isEmpty() || !mayAct(found.get(), performer)) {
            return DriverMilestoneOutcome.notAssigned();
        }
        var trip = found.get();
        // văn phòng nhập bù đứng thay người lái hiện tại của chuyến
        boolean current =
                performer instanceof Performer.Office || performer.userId().equals(trip.driverUserId());
        return callback.run(trip, current);
    }

    private boolean mayAct(TripStore.TripRow trip, Performer performer) {
        return performer instanceof Performer.Office
                || performer.userId().equals(trip.driverUserId())
                || wasAssigned(trip.companyId(), trip.id(), performer.userId());
    }

    private boolean wasAssigned(UUID companyId, UUID tripId, UUID driverUserId) {
        return assignments.assignedDriverIds(companyId, tripId).stream()
                .anyMatch(id -> fleet.findDriver(companyId, id)
                        .map(d -> d.userId().equals(driverUserId))
                        .orElse(false));
    }

    private Instant now() {
        return Instant.now(clock);
    }
}
