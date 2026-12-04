package vn.anlogistics.tms.fleet.application;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.fleet.infrastructure.DriverLeaveStore;
import vn.anlogistics.tms.fleet.infrastructure.DriverStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

@Component
public class UpdateDriverLeaveUseCase {

    public record Command(
            LocalDate fromDate, LocalDate toDate, @Nullable String note, long version) {}

    private final CompanyContext context;
    private final DriverStore drivers;
    private final DriverLeaveStore leaves;
    private final ApplicationEventPublisher events;

    UpdateDriverLeaveUseCase(
            CompanyContext context, DriverStore drivers, DriverLeaveStore leaves, ApplicationEventPublisher events) {
        this.context = context;
        this.drivers = drivers;
        this.leaves = leaves;
        this.events = events;
    }

    @Transactional
    @RequiresPermission(Permission.FLEET_STATUS)
    public DriverLeaveDto handle(UUID driverId, UUID leaveId, Command cmd) {
        var companyId = context.requireCompanyId();
        var actorId = context.currentActor().map(Actor::userId).orElseThrow();
        if (drivers.findById(companyId, driverId).isEmpty()) {
            throw new BusinessRuleViolation(ErrorCode.NOT_FOUND);
        }
        var before = leaves.findById(companyId, driverId, leaveId)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        if (cmd.fromDate().isAfter(cmd.toDate())) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation(
                            "toDate", "INVALID_RANGE", "Ngày kết thúc nghỉ phải từ ngày bắt đầu trở đi")));
        }
        var after = leaves.update(
                companyId, driverId, leaveId, actorId, cmd.fromDate(), cmd.toDate(), cmd.note(), cmd.version());
        events.publishEvent(new AuditRecord(
                companyId,
                "DRIVER_LEAVE_UPDATED",
                "DriverLeave",
                after.id(),
                Map.of(
                        "fromDate", before.fromDate().toString(),
                        "toDate", before.toDate().toString()),
                Map.of(
                        "fromDate", after.fromDate().toString(),
                        "toDate", after.toDate().toString()),
                null,
                cmd.note()));
        return DriverLeaveDto.from(after);
    }
}
