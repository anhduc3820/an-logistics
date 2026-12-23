package vn.anlogistics.tms.execution.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.execution.infrastructure.DriverEventStore;
import vn.anlogistics.tms.execution.infrastructure.UndeliveredEventStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.execution.UndeliveredEventResolved;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** Văn phòng kết thúc một sự kiện điện thoại không gửi được ({@code POST /undelivered-events/{id}/resolve}, Đ-62). */
@Service
public class ResolveUndeliveredEventUseCase {

    public enum Resolution {
        ENTERED,
        DISMISSED
    }

    public record Command(
            UUID id, Resolution resolution, @Nullable String note, long version) {}

    private final CompanyContext context;
    private final UndeliveredEventStore store;
    private final DriverEventStore driverEvents;
    private final ApplicationEventPublisher events;
    private final IdGenerator ids;
    private final Clock clock;

    ResolveUndeliveredEventUseCase(
            CompanyContext context,
            UndeliveredEventStore store,
            DriverEventStore driverEvents,
            ApplicationEventPublisher events,
            IdGenerator ids,
            Clock clock) {
        this.context = context;
        this.store = store;
        this.driverEvents = driverEvents;
        this.events = events;
        this.ids = ids;
        this.clock = clock;
    }

    @RequiresPermission(Permission.TRIP_BACKFILL)
    @Transactional
    public void handle(Command cmd) {
        UUID companyId = context.requireCompanyId();
        UUID actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var row = store.findById(companyId, cmd.id()).orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        if (row.version() != cmd.version()) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT);
        }
        String given = cmd.note();
        String note = given == null || given.isBlank() ? null : given.trim();
        if (cmd.resolution() == Resolution.DISMISSED && note == null) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation("note", "NOTE_REQUIRED", "Bỏ qua thao tác phải có ghi chú")));
        }
        // "đã nhập" chỉ đúng khi chính sự kiện đó đã có trong driver_events
        if (!"OPEN".equals(row.resolution())
                || (cmd.resolution() == Resolution.ENTERED && !driverEvents.existsById(cmd.id()))) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION);
        }
        Instant now = Instant.now(clock);
        String resolution = cmd.resolution().name();
        if (!store.resolve(companyId, cmd.id(), cmd.version(), resolution, note, actorId, now)) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT);
        }
        events.publishEvent(
                new UndeliveredEventResolved(ids.newId(), now, companyId, cmd.id(), resolution, note, actorId));
        events.publishEvent(new AuditRecord(
                companyId,
                "UNDELIVERED_EVENT_RESOLVED",
                "UndeliveredEvent",
                cmd.id(),
                null,
                Map.of("resolution", resolution),
                null,
                note));
    }
}
