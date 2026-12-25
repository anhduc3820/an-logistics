package vn.anlogistics.tms.execution.application;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.dispatch.DispatchApi.DriverMilestoneOutcome;
import vn.anlogistics.tms.execution.domain.DriverEventBatchEngine.HandlerDecision;
import vn.anlogistics.tms.execution.domain.ProofKind;
import vn.anlogistics.tms.execution.infrastructure.ProofObjectVerifier;
import vn.anlogistics.tms.execution.infrastructure.ProofStore;
import vn.anlogistics.tms.execution.infrastructure.ShiftStore;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;

/**
 * Xử lý bắt đầu chuyến và các mốc giờ tại điểm dừng: {@code TRIP_STARTED}, {@code STOP_ARRIVED},
 * {@code STOP_WORK_STARTED}, {@code STOP_DEPARTED}, {@code STOP_SKIPPED}, {@code STOPS_REORDERED} (P11-T01; DRV-04,
 * BR-10, BR-11, BR-14, BR-27, Đ-29, Đ-39).
 */
@Component
class StopMilestoneEventHandler implements DriverEventHandler {

    private static final String SKIP_GROUP = "SKIP";
    private static final String FLAG_GEOFENCE_MISMATCH = "geofence_mismatch";
    private static final String FLAG_OUT_OF_ORDER = "out_of_order";
    private static final BigDecimal MAX_ODOMETER_KM = new BigDecimal("999999999.9");

    private final DispatchApi dispatch;
    private final SettingsApi settings;
    private final ShiftStore shiftStore;
    private final ProofObjectVerifier proofVerifier;
    private final ProofStore proofStore;

    StopMilestoneEventHandler(
            DispatchApi dispatch,
            SettingsApi settings,
            ShiftStore shiftStore,
            ProofObjectVerifier proofVerifier,
            ProofStore proofStore) {
        this.dispatch = dispatch;
        this.settings = settings;
        this.shiftStore = shiftStore;
        this.proofVerifier = proofVerifier;
        this.proofStore = proofStore;
    }

    @Override
    public Set<String> supportedTypes() {
        return Set.of(
                "TRIP_STARTED",
                "TRIP_COMPLETED",
                "STOP_ARRIVED",
                "STOP_WORK_STARTED",
                "STOP_DEPARTED",
                "STOP_SKIPPED",
                "STOPS_REORDERED");
    }

    @Override
    public HandlerDecision handle(DriverEventContext ctx) {
        UUID tripId = ctx.event().tripId();
        if (tripId == null) {
            return HandlerDecision.rejected("TRIP_ID_REQUIRED");
        }
        return switch (ctx.event().type()) {
            case "TRIP_STARTED" -> handleTripStarted(ctx, tripId);
            case "TRIP_COMPLETED" -> handleTripCompleted(ctx, tripId);
            case "STOP_ARRIVED" -> handleStopArrived(ctx, tripId);
            case "STOP_WORK_STARTED" -> handleStopWorkStarted(ctx, tripId);
            case "STOP_DEPARTED" -> handleStopDeparted(ctx, tripId);
            case "STOP_SKIPPED" -> handleStopSkipped(ctx, tripId);
            case "STOPS_REORDERED" -> handleStopsReordered(ctx, tripId);
            default -> HandlerDecision.rejected("UNSUPPORTED_EVENT_TYPE");
        };
    }

    private HandlerDecision handleTripStarted(DriverEventContext ctx, UUID tripId) {
        var backfill = ctx.backfill();
        if (backfill != null) {
            return backfillTripStarted(ctx, tripId, backfill.outsourced());
        }
        BigDecimal odometerKm = parseDecimal(ctx.event().payload().get("odometerKm"));
        if (odometerKm == null) {
            return HandlerDecision.rejected("ODOMETER_REQUIRED");
        }
        if (!isValidOdometer(odometerKm)) {
            return HandlerDecision.rejected("ODOMETER_INVALID");
        }
        String photoKey = text(ctx, "odometerPhotoKey");
        if (photoKey == null) {
            return HandlerDecision.rejected("ODOMETER_PHOTO_REQUIRED");
        }
        var verifiedRes = proofVerifier.verify(ctx.companyId(), photoKey, ProofKind.ODOMETER_PHOTO);
        if (verifiedRes instanceof ProofObjectVerifier.VerificationResult.Invalid inv) {
            return HandlerDecision.rejected(inv.reasonCode());
        }
        var verified = ((ProofObjectVerifier.VerificationResult.Verified) verifiedRes).object();
        boolean captureFallback = fallbackKeys(ctx).contains(photoKey);

        var outcome = dispatch.startTrip(
                ctx.companyId(),
                ctx.performer(),
                tripId,
                odometerKm,
                ctx.event().deviceTime());
        UUID driverUserId = Objects.requireNonNull(ctx.driverUserId());
        return switch (outcome.result()) {
            case NOT_ASSIGNED ->
                HandlerDecision.rejected(outcome.rejectReason() != null ? outcome.rejectReason() : "TRIP_NOT_ASSIGNED");
            case CONFLICT -> HandlerDecision.conflict(List.of());
            case APPLIED -> {
                // BR-27: tự mở ca nếu chưa có và gắn chuyến vào ca (shift_trips)
                var shift = shiftStore.ensureOpenShift(
                        ctx.companyId(), driverUserId, ctx.event().deviceTime());
                shiftStore.touchLastActivity(shift, ctx.event().deviceTime(), ctx.serverTime(), driverUserId);
                shiftStore.linkTripToShift(shift.id(), tripId, ctx.companyId());

                List<String> flags = outcome.outOfOrder() ? List.of(FLAG_OUT_OF_ORDER) : List.of();
                Runnable saveProof = () -> proofStore.insert(new ProofStore.ProofRow(
                        verified.proofId(),
                        ctx.companyId(),
                        ctx.event().eventId(),
                        null,
                        ProofKind.ODOMETER_PHOTO,
                        verified.s3Key(),
                        verified.sha256Hex(),
                        verified.contentType(),
                        verified.bytes(),
                        captureFallback,
                        ctx.event().deviceTime(),
                        ctx.serverTime()));
                yield flags.isEmpty()
                        ? HandlerDecision.appliedAfterPersist(saveProof)
                        : HandlerDecision.appliedWithFlags(flags, saveProof);
            }
        };
    }

    /** Nhập bù (Đ-42): ảnh chứng từ của lô thay ảnh đồng hồ; xe thuê ngoài không bắt buộc km; không mở ca. */
    private HandlerDecision backfillTripStarted(DriverEventContext ctx, UUID tripId, boolean outsourced) {
        Object raw = ctx.event().payload().get("odometerKm");
        BigDecimal odometerKm = parseDecimal(raw);
        if (odometerKm == null && (raw != null || !outsourced)) {
            return HandlerDecision.rejected(raw == null ? "ODOMETER_REQUIRED" : "ODOMETER_INVALID");
        }
        if (odometerKm != null && !isValidOdometer(odometerKm)) {
            return HandlerDecision.rejected("ODOMETER_INVALID");
        }
        return toDecision(dispatch.startTrip(
                ctx.companyId(),
                ctx.performer(),
                tripId,
                odometerKm,
                ctx.event().deviceTime()));
    }

    private static boolean isValidOdometer(BigDecimal km) {
        return km.signum() >= 0 && km.stripTrailingZeros().scale() <= 1 && km.compareTo(MAX_ODOMETER_KM) <= 0;
    }

    /** BR-14: km cuối và ảnh đồng hồ; đồng hồ hỏng ({@code odometerBroken}) thì bỏ trống km, ảnh không bắt buộc. */
    private HandlerDecision handleTripCompleted(DriverEventContext ctx, UUID tripId) {
        boolean broken = Boolean.TRUE.equals(ctx.event().payload().get("odometerBroken"));
        BigDecimal odometerKm =
                broken ? null : parseDecimal(ctx.event().payload().get("odometerKm"));
        var backfill = ctx.backfill();
        if (!broken && odometerKm == null && (backfill == null || !backfill.outsourced())) {
            return HandlerDecision.rejected("ODOMETER_REQUIRED");
        }
        if (odometerKm != null && !isValidOdometer(odometerKm)) {
            return HandlerDecision.rejected("ODOMETER_INVALID");
        }
        // nhập bù không có ảnh đồng hồ: ảnh chứng từ của lô thay (Đ-42)
        String photoKey = backfill == null ? text(ctx, "odometerPhotoKey") : null;
        if (!broken && backfill == null && photoKey == null) {
            return HandlerDecision.rejected("ODOMETER_PHOTO_REQUIRED");
        }
        ProofObjectVerifier.VerificationResult.Verified photo = null;
        if (photoKey != null) {
            var result = proofVerifier.verify(ctx.companyId(), photoKey, ProofKind.ODOMETER_PHOTO);
            if (result instanceof ProofObjectVerifier.VerificationResult.Invalid invalid) {
                return HandlerDecision.rejected(invalid.reasonCode());
            }
            photo = (ProofObjectVerifier.VerificationResult.Verified) result;
        }

        var outcome = dispatch.completeTrip(
                ctx.companyId(),
                ctx.performer(),
                tripId,
                odometerKm,
                ctx.event().deviceTime());
        if (outcome.result() != DispatchApi.DriverActionResult.APPLIED) {
            return toDecision(outcome);
        }
        UUID driverUserId = ctx.driverUserId();
        if (backfill == null && driverUserId != null) {
            shiftStore
                    .findOpenShift(ctx.companyId(), driverUserId)
                    .ifPresent(shift -> shiftStore.touchLastActivity(
                            shift, ctx.event().deviceTime(), ctx.serverTime(), driverUserId));
        }
        if (photo == null) {
            return HandlerDecision.applied();
        }
        var verified = photo.object();
        boolean captureFallback = fallbackKeys(ctx).contains(photoKey);
        return HandlerDecision.appliedAfterPersist(() -> proofStore.insert(new ProofStore.ProofRow(
                verified.proofId(),
                ctx.companyId(),
                ctx.event().eventId(),
                null,
                ProofKind.ODOMETER_PHOTO,
                verified.s3Key(),
                verified.sha256Hex(),
                verified.contentType(),
                verified.bytes(),
                captureFallback,
                ctx.event().deviceTime(),
                ctx.serverTime())));
    }

    private HandlerDecision handleStopArrived(DriverEventContext ctx, UUID tripId) {
        UUID stopId = ctx.event().stopId();
        if (stopId == null) {
            return HandlerDecision.rejected("STOP_ID_REQUIRED");
        }
        int defaultRadius = settings.get(ctx.companyId(), SettingKey.GEOFENCE_DEFAULT_RADIUS_M);
        var loc = ctx.acceptedLocation();
        var outcome = dispatch.arriveStop(
                ctx.companyId(),
                ctx.performer(),
                tripId,
                stopId,
                loc != null ? loc.lat() : null,
                loc != null ? loc.lon() : null,
                defaultRadius,
                ctx.event().deviceTime());
        return toDecision(outcome);
    }

    private HandlerDecision handleStopWorkStarted(DriverEventContext ctx, UUID tripId) {
        UUID stopId = ctx.event().stopId();
        if (stopId == null) {
            return HandlerDecision.rejected("STOP_ID_REQUIRED");
        }
        String handledBy = text(ctx, "handledBy");
        if (handledBy == null) {
            return HandlerDecision.rejected("HANDLED_BY_REQUIRED");
        }
        var outcome = dispatch.startStopWork(
                ctx.companyId(),
                ctx.performer(),
                tripId,
                stopId,
                handledBy,
                ctx.event().deviceTime());
        return toDecision(outcome);
    }

    private HandlerDecision handleStopDeparted(DriverEventContext ctx, UUID tripId) {
        UUID stopId = ctx.event().stopId();
        if (stopId == null) {
            return HandlerDecision.rejected("STOP_ID_REQUIRED");
        }
        var outcome = dispatch.departStop(
                ctx.companyId(), ctx.performer(), tripId, stopId, ctx.event().deviceTime());
        return toDecision(outcome);
    }

    private HandlerDecision handleStopSkipped(DriverEventContext ctx, UUID tripId) {
        UUID stopId = ctx.event().stopId();
        if (stopId == null) {
            return HandlerDecision.rejected("STOP_ID_REQUIRED");
        }
        var reasonErr = validateSkipReason(ctx);
        if (reasonErr != null) {
            return HandlerDecision.rejected(reasonErr);
        }
        String reasonCode = text(ctx, "reasonCode");
        String note = text(ctx, "note");
        var outcome = dispatch.skipStop(
                ctx.companyId(),
                ctx.performer(),
                tripId,
                stopId,
                Objects.requireNonNull(reasonCode),
                note,
                ctx.event().deviceTime());
        return toDecision(outcome);
    }

    private HandlerDecision handleStopsReordered(DriverEventContext ctx, UUID tripId) {
        var reasonErr = validateSkipReason(ctx);
        if (reasonErr != null) {
            return HandlerDecision.rejected(reasonErr);
        }
        List<UUID> stopIds = parseUuidList(ctx.event().payload().get("stopIds"));
        if (stopIds == null || stopIds.isEmpty()) {
            return HandlerDecision.rejected("STOP_SEQUENCE_INVALID");
        }
        String reasonCode = text(ctx, "reasonCode");
        String note = text(ctx, "note");
        var outcome = dispatch.reorderStops(
                ctx.companyId(),
                ctx.performer(),
                tripId,
                stopIds,
                Objects.requireNonNull(reasonCode),
                note,
                ctx.event().deviceTime());
        return toDecision(outcome);
    }

    private @Nullable String validateSkipReason(DriverEventContext ctx) {
        String reasonCode = text(ctx, "reasonCode");
        if (reasonCode == null) {
            return "REASON_REQUIRED";
        }
        var reason = settings.listActiveReasonCodes(ctx.companyId()).stream()
                .filter(r -> r.groupCode().equals(SKIP_GROUP) && r.code().equals(reasonCode))
                .findFirst();
        if (reason.isEmpty()) {
            return "REASON_INVALID";
        }
        String note = text(ctx, "note");
        if (reason.get().requiresNote() && note == null) {
            return "REASON_NOTE_REQUIRED";
        }
        return null;
    }

    private static HandlerDecision toDecision(DriverMilestoneOutcome outcome) {
        return switch (outcome.result()) {
            case NOT_ASSIGNED ->
                HandlerDecision.rejected(outcome.rejectReason() != null ? outcome.rejectReason() : "TRIP_NOT_ASSIGNED");
            case CONFLICT -> HandlerDecision.conflict(List.of());
            case APPLIED -> {
                List<String> flags = new ArrayList<>(2);
                if (outcome.geofenceMismatch()) {
                    flags.add(FLAG_GEOFENCE_MISMATCH);
                }
                if (outcome.outOfOrder()) {
                    flags.add(FLAG_OUT_OF_ORDER);
                }
                yield flags.isEmpty() ? HandlerDecision.applied() : HandlerDecision.appliedWithFlags(flags);
            }
        };
    }

    static Set<String> fallbackKeys(DriverEventContext ctx) {
        Object raw = ctx.event().payload().get("captureFallbackKeys");
        if (!(raw instanceof List<?> list)) {
            return Set.of();
        }
        Set<String> keys = new HashSet<>();
        for (Object item : list) {
            if (item instanceof String s && !s.isBlank()) {
                keys.add(s);
            }
        }
        return keys;
    }

    private static @Nullable BigDecimal parseDecimal(@Nullable Object raw) {
        if (raw == null) {
            return null;
        }
        try {
            if (raw instanceof BigDecimal bd) {
                return bd;
            }
            if (raw instanceof Number n) {
                return new BigDecimal(n.toString());
            }
            if (raw instanceof String s && !s.isBlank()) {
                return new BigDecimal(s.trim());
            }
            return null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static @Nullable List<UUID> parseUuidList(@Nullable Object raw) {
        if (!(raw instanceof List<?> list)) {
            return null;
        }
        List<UUID> uuids = new ArrayList<>(list.size());
        for (Object item : list) {
            if (!(item instanceof String s)) {
                return null;
            }
            try {
                uuids.add(UUID.fromString(s.trim()));
            } catch (IllegalArgumentException ex) {
                return null;
            }
        }
        return uuids;
    }

    private static @Nullable String text(DriverEventContext ctx, String key) {
        return ctx.event().payload().get(key) instanceof String value && !value.isBlank() ? value.trim() : null;
    }
}
