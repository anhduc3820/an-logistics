package vn.anlogistics.tms.execution.application;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.execution.domain.BackfillPolicy;
import vn.anlogistics.tms.execution.domain.ClockSkewPolicy;
import vn.anlogistics.tms.execution.domain.DriverEventBatchEngine;
import vn.anlogistics.tms.execution.domain.DriverEventBatchResult;
import vn.anlogistics.tms.execution.domain.DriverEventStoredResult;
import vn.anlogistics.tms.execution.domain.EventLocation;
import vn.anlogistics.tms.execution.domain.ProofKind;
import vn.anlogistics.tms.execution.infrastructure.DriverEventStore;
import vn.anlogistics.tms.execution.infrastructure.ProofObjectVerifier;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * Điều phối nhập bù thay tài xế ({@code POST /trips/{id}/backfill-events}, DSP-05, DSP-06, BR-18, Đ-24): cùng định dạng
 * và cùng các handler với {@code /driver/events:batch}, {@code source = BACKFILL}, mỗi sự kiện một giao dịch. Không mở
 * ca, không ghi vị trí, không xét lệch đồng hồ, không tạo việc xung đột (người nhập thấy kết quả ngay).
 */
@Service
public class BackfillEventsUseCase {

    private static final String REASON_GROUP = "BACKFILL";
    private static final String FLAG_BACKFILLED = "backfilled";

    private final CompanyContext context;
    private final DispatchApi dispatch;
    private final SettingsApi settings;
    private final DriverEventStore store;
    private final ProofCollector proofs;
    private final UndeliveredEventResolver undeliveredEvents;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate perEventTx;
    private final Map<String, DriverEventHandler> handlersByType = new HashMap<>();

    BackfillEventsUseCase(
            CompanyContext context,
            DispatchApi dispatch,
            SettingsApi settings,
            DriverEventStore store,
            ProofCollector proofs,
            UndeliveredEventResolver undeliveredEvents,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events,
            PlatformTransactionManager transactionManager,
            List<DriverEventHandler> handlers) {
        this.context = context;
        this.dispatch = dispatch;
        this.settings = settings;
        this.store = store;
        this.proofs = proofs;
        this.undeliveredEvents = undeliveredEvents;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
        this.perEventTx = new TransactionTemplate(transactionManager);
        this.perEventTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        handlers.forEach(h -> h.supportedTypes().forEach(type -> handlersByType.put(type, h)));
    }

    public record Command(
            UUID tripId,
            @Nullable String reasonCode,
            @Nullable String note,
            List<String> documentPhotoKeys,
            List<DriverEventBatchEngine.IncomingEvent> events) {

        public Command {
            documentPhotoKeys = List.copyOf(new LinkedHashSet<>(documentPhotoKeys));
            events = List.copyOf(events);
        }
    }

    @RequiresPermission(Permission.TRIP_BACKFILL)
    public List<ProcessDriverEventsBatchUseCase.EventResultItem> handle(Command cmd) {
        UUID companyId = context.requireCompanyId();
        UUID actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var crew = dispatch.tripCrew(companyId, cmd.tripId())
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        Instant serverTime = Instant.now(clock);
        requireAllowed(companyId, cmd, serverTime);
        var documents = verifyDocuments(companyId, cmd.documentPhotoKeys());

        var results = new ArrayList<ProcessDriverEventsBatchUseCase.EventResultItem>();
        var summary = new ArrayList<String>();
        for (var incoming : DriverEventBatchEngine.sortByDeviceTime(cmd.events())) {
            var event = withBackfillPayload(cmd, incoming);
            var outcome = process(companyId, actorId, crew, documents, event, serverTime);
            results.add(new ProcessDriverEventsBatchUseCase.EventResultItem(
                    outcome.eventId(), outcome.result(), flagsOf(outcome), outcome.rejectReason()));
            summary.add(incoming.type() + ":" + outcome.result().name());
        }
        perEventTx.executeWithoutResult(status -> events.publishEvent(new AuditRecord(
                companyId, "TRIP_BACKFILLED", "Trip", cmd.tripId(), null, summary, cmd.reasonCode(), cmd.note())));
        return results;
    }

    /** Sự kiện được ghi thì kết quả trả về mang cùng cờ {@code backfilled} với dòng đã lưu. */
    private static List<String> flagsOf(DriverEventBatchEngine.EventOutcome outcome) {
        var flags = new ArrayList<>(outcome.flags());
        if (outcome.result() != DriverEventBatchResult.REJECTED
                && outcome.result() != DriverEventBatchResult.DUPLICATE) {
            flags.add(FLAG_BACKFILLED);
        }
        return flags;
    }

    private void requireAllowed(UUID companyId, Command cmd, Instant now) {
        var reasons = settings.listActiveReasonCodes(companyId).stream()
                .filter(r -> REASON_GROUP.equals(r.groupCode()))
                .collect(Collectors.toMap(
                        SettingsApi.ReasonCodeSummary::code, SettingsApi.ReasonCodeSummary::requiresNote));
        var violations = BackfillPolicy.check(
                cmd.reasonCode(),
                cmd.note(),
                reasons,
                cmd.documentPhotoKeys(),
                cmd.events().stream()
                        .map(e -> new BackfillPolicy.Entry(
                                e.type(),
                                e.deviceTime(),
                                e.stopId(),
                                e.payload().get("handledBy") instanceof String s ? s : null))
                        .toList(),
                dispatch.billableTrip(companyId, cmd.tripId()).stream()
                        .flatMap(t -> t.stops().stream())
                        .filter(s -> s.handledBy() != null)
                        .map(DispatchApi.BillableStop::stopId)
                        .collect(Collectors.toSet()),
                now);
        if (violations.isEmpty()) {
            return;
        }
        boolean onlyReason = violations.stream().allMatch(v -> v.code().startsWith("REASON_"));
        throw new BusinessRuleViolation(
                onlyReason ? ErrorCode.REASON_REQUIRED : ErrorCode.VALIDATION_FAILED, violations);
    }

    private List<ProofObjectVerifier.VerifiedProofObject> verifyDocuments(UUID companyId, List<String> keys) {
        var verification = proofs.verify(companyId, new ProofCollector.Keys(List.of(), null, keys, Set.of()));
        return switch (verification) {
            case ProofCollector.Result.Invalid invalid ->
                throw new BusinessRuleViolation(
                        ErrorCode.VALIDATION_FAILED,
                        List.of(new FieldViolation(
                                "documentPhotoKeys", invalid.reasonCode(), "Ảnh chứng từ không hợp lệ")));
            case ProofCollector.Result.Verified verified ->
                verified.proofs().stream()
                        .map(ProofCollector.PendingProof::object)
                        .toList();
        };
    }

    /** Lý do và ảnh chứng từ nằm luôn trong sự kiện bất biến; không đè {@code reasonCode} của việc bỏ qua điểm. */
    private static DriverEventBatchEngine.IncomingEvent withBackfillPayload(
            Command cmd, DriverEventBatchEngine.IncomingEvent event) {
        var payload = new HashMap<String, Object>(event.payload());
        payload.put("backfillReasonCode", cmd.reasonCode());
        payload.put("backfillNote", cmd.note());
        payload.put("backfillDocumentPhotoKeys", cmd.documentPhotoKeys());
        return new DriverEventBatchEngine.IncomingEvent(
                event.eventId(),
                event.type(),
                cmd.tripId(),
                event.stopId(),
                event.stopTaskId(),
                event.deviceTime(),
                null,
                null,
                payload);
    }

    private DriverEventBatchEngine.EventOutcome process(
            UUID companyId,
            UUID actorId,
            DispatchApi.TripCrew crew,
            List<ProofObjectVerifier.VerifiedProofObject> documents,
            DriverEventBatchEngine.IncomingEvent incoming,
            Instant serverTime) {
        var outcome = perEventTx.execute(status -> {
            var evaluated = DriverEventBatchEngine.processSingle(
                    incoming,
                    serverTime,
                    ClockSkewPolicy.NO_CHECK,
                    false,
                    false,
                    storePort(companyId, actorId, crew, serverTime),
                    (event, location) -> handle(companyId, actorId, crew, documents, event, serverTime));
            if (evaluated.result() != DriverEventBatchResult.REJECTED) {
                undeliveredEvents.enteredByOffice(companyId, incoming.eventId(), actorId, serverTime);
            }
            return evaluated;
        });
        if (outcome == null) {
            throw new IllegalStateException("Transaction returned null outcome for event " + incoming.eventId());
        }
        return outcome;
    }

    private DriverEventBatchEngine.HandlerDecision handle(
            UUID companyId,
            UUID actorId,
            DispatchApi.TripCrew crew,
            List<ProofObjectVerifier.VerifiedProofObject> documents,
            DriverEventBatchEngine.IncomingEvent event,
            Instant serverTime) {
        var handler = handlersByType.get(event.type());
        if (handler == null) {
            return DriverEventBatchEngine.HandlerDecision.rejected("UNSUPPORTED_EVENT_TYPE");
        }
        // cùng một ảnh gắn cho nhiều sự kiện: mỗi dòng proofs một ID riêng, chung khoá S3
        var own = documents.stream()
                .map(d -> new ProofCollector.PendingProof(
                        new ProofObjectVerifier.VerifiedProofObject(
                                ids.newId(), d.s3Key(), d.sha256Hex(), d.contentType(), d.bytes()),
                        ProofKind.DOCUMENT_PHOTO,
                        false))
                .toList();
        var ctx = new DriverEventContext(
                companyId,
                crew.driverUserId(),
                null,
                serverTime,
                Optional.empty(),
                false,
                event,
                null,
                new DispatchApi.Performer.Office(actorId),
                new DriverEventContext.Backfill(crew.outsourced(), own));
        var decision = handler.handle(ctx);
        if (decision.result() == DriverEventBatchResult.REJECTED || !decision.persistEvent()) {
            return decision;
        }
        Runnable inner = decision.afterEventPersisted();
        return new DriverEventBatchEngine.HandlerDecision(decision.result(), decision.flags(), null, true, () -> {
            if (inner != null) {
                inner.run();
            }
            proofs.save(ctx, event.stopTaskId(), own);
        });
    }

    private DriverEventBatchEngine.EventStorePort storePort(
            UUID companyId, UUID actorId, DispatchApi.TripCrew crew, Instant serverTime) {
        return new DriverEventBatchEngine.EventStorePort() {
            @Override
            public boolean existsById(UUID eventId) {
                return store.existsById(eventId);
            }

            @Override
            public boolean insertIfAbsent(
                    DriverEventBatchEngine.IncomingEvent event,
                    DriverEventStoredResult result,
                    List<String> flags,
                    @Nullable EventLocation location) {
                var marked = new ArrayList<>(flags);
                marked.add(FLAG_BACKFILLED);
                return store.insertBackfill(
                        event.eventId(),
                        companyId,
                        crew.driverUserId(),
                        new DriverEventStore.Entry(crew.driverId(), actorId),
                        Objects.requireNonNull(event.tripId()),
                        event.stopId(),
                        event.stopTaskId(),
                        event.type(),
                        event.payload(),
                        event.deviceTime(),
                        serverTime,
                        result,
                        marked);
            }
        };
    }
}
