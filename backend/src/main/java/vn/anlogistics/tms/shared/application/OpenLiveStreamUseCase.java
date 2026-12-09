package vn.anlogistics.tms.shared.application;

import java.util.EnumSet;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.SseMessage.Type;
import vn.anlogistics.tms.shared.SseSubscriptions;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.PermissionChecker;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * {@code GET /stream}: mở luồng SSE của công ty người dùng (TRK-01, DSP-03). Người có {@code map.view} nhận tin vị trí,
 * người có {@code trip.read} nhận tin chuyến và việc cần xử lý; mỗi người chỉ nhận loại tin mình được xem.
 */
@Component
public class OpenLiveStreamUseCase {

    private final CompanyContext context;
    private final SseSubscriptions subscriptions;
    private final PermissionChecker permissions;

    OpenLiveStreamUseCase(CompanyContext context, SseSubscriptions subscriptions, PermissionChecker permissions) {
        this.context = context;
        this.subscriptions = subscriptions;
        this.permissions = permissions;
    }

    @RequiresPermission(anyOf = {Permission.MAP_VIEW, Permission.TRIP_READ})
    public SseEmitter handle() {
        var actor = context.currentActor().orElseThrow();
        var types = EnumSet.of(Type.HEARTBEAT);
        if (permissions.isAllowed(actor, Permission.MAP_VIEW)) {
            types.add(Type.POSITION);
        }
        if (permissions.isAllowed(actor, Permission.TRIP_READ)) {
            types.add(Type.TRIP);
            types.add(Type.WORK_ITEM);
        }
        return subscriptions.open(context.requireCompanyId(), types);
    }
}
