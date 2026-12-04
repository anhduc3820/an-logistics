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
public class CreateDriverLeaveUseCase {

    public record Command(
            LocalDate fromDate, LocalDate toDate, @Nullable String note) {}

    private final CompanyContext context;
    private final DriverStore drivers;
    private final DriverLeaveStore leaves;
    private final ApplicationEventPublisher events;

    CreateDriverLeaveUseCase(
            CompanyContext context, DriverStore drivers, DriverLeaveStore leaves, ApplicationEventPublisher events) {
        this.context = context;
        this.drivers = drivers;
        this.leaves = leaves;
        this.events = events;
    }

    @Transactional
    @RequiresPermission(Permission.FLEET_STATUS)
    public DriverLeaveDto handle(UUID driverId, Command cmd) {
        var companyId = context.requireCompanyId();
        var actorId = context.currentActor().map(Actor::userId).orElseThrow();
        if (drivers.findById(companyId, driverId).isEmpty()) {
            throw new BusinessRuleViolation(ErrorCode.NOT_FOUND);
        }
        if (cmd.fromDate().isAfter(cmd.toDate())) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation(
                            "toDate", "INVALID_RANGE", "Ngày kết thúc nghỉ phải từ ngày bắt đầu trở đi")));
        }
        var row = leaves.create(companyId, driverId, actorId, cmd.fromDate(), cmd.toDate(), cmd.note());
        events.publishEvent(new AuditRecord(
                companyId,
                "DRIVER_LEAVE_CREATED",
                "DriverLeave",
                row.id(),
                null,
                Map.of(
                        "driverId", driverId.toString(),
                        "fromDate", row.fromDate().toString(),
                        "toDate", row.toDate().toString()),
                null,
                cmd.note()));
        return DriverLeaveDto.from(row);
    }
}
