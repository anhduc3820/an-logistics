package vn.anlogistics.tms.execution.application;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.execution.domain.DriverEventBatchEngine.HandlerDecision;
import vn.anlogistics.tms.execution.domain.ProofKind;
import vn.anlogistics.tms.execution.infrastructure.IncidentStore;
import vn.anlogistics.tms.execution.infrastructure.ProofObjectVerifier;
import vn.anlogistics.tms.execution.infrastructure.ProofStore;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.execution.IncidentReported;
import vn.anlogistics.tms.shared.events.execution.SosRaised;

/**
 * Xử lý {@code INCIDENT_REPORTED} (chỉ khi đang trong ca) và {@code SOS_RAISED} (luôn nhận, ngoài ca thì gắn cờ; Đ-60
 * DEC-03) (DRV-08, Đ-19). Chuyến lấy từ chuyến đang chạy của tài xế, không tin mã chuyến trên máy.
 */
@Component
class IncidentEventHandler implements DriverEventHandler {

    private static final String SOS = "SOS_RAISED";
    private static final String FLAG_OUTSIDE_SHIFT = "outside_shift";
    private static final String REASON_GROUP = "INCIDENT";

    private final DispatchApi dispatch;
    private final SettingsApi settings;
    private final IncidentStore incidents;
    private final ProofObjectVerifier proofVerifier;
    private final ProofStore proofStore;
    private final IdGenerator ids;
    private final ApplicationEventPublisher events;

    IncidentEventHandler(
            DispatchApi dispatch,
            SettingsApi settings,
            IncidentStore incidents,
            ProofObjectVerifier proofVerifier,
            ProofStore proofStore,
            IdGenerator ids,
            ApplicationEventPublisher events) {
        this.dispatch = dispatch;
        this.settings = settings;
        this.incidents = incidents;
        this.proofVerifier = proofVerifier;
        this.proofStore = proofStore;
        this.ids = ids;
        this.events = events;
    }

    @Override
    public Set<String> supportedTypes() {
        return Set.of("INCIDENT_REPORTED", SOS);
    }

    @Override
    public HandlerDecision handle(DriverEventContext ctx) {
        boolean sos = SOS.equals(ctx.event().type());
        boolean outsideShift = !ctx.inActiveShift();
        if (outsideShift && !sos) {
            return HandlerDecision.rejected("SHIFT_REQUIRED");
        }
        String note = text(ctx, "note");
        String type = null;
        var photos = new ArrayList<ProofObjectVerifier.VerificationResult.Verified>();
        if (!sos) {
            type = text(ctx, "incidentType");
            if (type == null) {
                return HandlerDecision.rejected("REASON_REQUIRED");
            }
            String code = type;
            var reason = settings.listActiveReasonCodes(ctx.companyId()).stream()
                    .filter(r -> r.groupCode().equals(REASON_GROUP) && r.code().equals(code))
                    .findFirst();
            if (reason.isEmpty()) {
                return HandlerDecision.rejected("REASON_INVALID");
            }
            if (reason.get().requiresNote() && note == null) {
                return HandlerDecision.rejected("REASON_NOTE_REQUIRED");
            }
            for (String key : keys(ctx, "photoKeys")) {
                var result = proofVerifier.verify(ctx.companyId(), key, ProofKind.PHOTO);
                if (result instanceof ProofObjectVerifier.VerificationResult.Invalid invalid) {
                    return HandlerDecision.rejected(invalid.reasonCode());
                }
                photos.add((ProofObjectVerifier.VerificationResult.Verified) result);
            }
            if (reason.get().requiresPhoto() && photos.isEmpty()) {
                return HandlerDecision.rejected("PHOTO_REQUIRED");
            }
        }

        var active = dispatch.incidentVehicleOf(ctx.companyId(), ctx.driverUserId());
        UUID tripId = active.map(DispatchApi.ActiveVehicle::tripId).orElse(null);
        UUID vehicleId = active.map(DispatchApi.ActiveVehicle::vehicleId).orElse(null);
        var location = ctx.acceptedLocation();
        UUID incidentId = ids.newId();
        var row = new IncidentStore.Row(
                incidentId,
                ctx.companyId(),
                ctx.event().eventId(),
                tripId,
                vehicleId,
                type,
                note,
                location == null ? null : location.lat(),
                location == null ? null : location.lon(),
                ctx.event().deviceTime());

        var fallback = keys(ctx, "captureFallbackKeys");
        String incidentType = type;
        // phát sau khi sự kiện đã vào bảng: bản gửi trùng cùng lúc bị từ chối ở đó nên không báo động lần hai
        Runnable persist = () -> {
            incidents.insert(row);
            if (incidentType == null) {
                events.publishEvent(new SosRaised(
                        ids.newId(),
                        ctx.serverTime(),
                        ctx.companyId(),
                        ctx.driverUserId(),
                        tripId,
                        incidentId,
                        ctx.event().eventId(),
                        outsideShift,
                        ctx.event().deviceTime()));
            } else {
                events.publishEvent(new IncidentReported(
                        ids.newId(),
                        ctx.serverTime(),
                        ctx.companyId(),
                        ctx.driverUserId(),
                        tripId,
                        incidentId,
                        ctx.event().eventId(),
                        incidentType));
            }
            photos.forEach(p -> {
                var object = p.object();
                proofStore.insert(new ProofStore.ProofRow(
                        object.proofId(),
                        ctx.companyId(),
                        ctx.event().eventId(),
                        null,
                        ProofKind.PHOTO,
                        object.s3Key(),
                        object.sha256Hex(),
                        object.contentType(),
                        object.bytes(),
                        fallback.contains(object.s3Key()),
                        ctx.event().deviceTime(),
                        ctx.serverTime()));
            });
        };
        return outsideShift
                ? HandlerDecision.appliedWithFlags(List.of(FLAG_OUTSIDE_SHIFT), persist)
                : HandlerDecision.appliedAfterPersist(persist);
    }

    private static List<String> keys(DriverEventContext ctx, String name) {
        return ctx.event().payload().get(name) instanceof List<?> list
                ? list.stream()
                        .filter(String.class::isInstance)
                        .map(String.class::cast)
                        .toList()
                : List.of();
    }

    private static @Nullable String text(DriverEventContext ctx, String key) {
        return ctx.event().payload().get(key) instanceof String value && !value.isBlank() ? value : null;
    }
}
