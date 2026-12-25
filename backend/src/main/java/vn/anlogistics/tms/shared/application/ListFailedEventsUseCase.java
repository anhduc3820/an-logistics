package vn.anlogistics.tms.shared.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.ClassUtils;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * {@code GET /system/failed-events}: sự kiện đã phát lại đủ 10 lần mà nơi nhận vẫn lỗi (tab 4 § Sự kiện nghiệp vụ).
 * Bảng của Modulith không có công ty, nên danh sách là của cả hệ thống; chỉ trả tên, số lần và thời điểm.
 */
@Component
public class ListFailedEventsUseCase {

    /** Cũ trước; nhiều hơn chừng này thì {@code total} cho biết. */
    private static final int LIMIT = 200;

    /** @param replayable sai khi lớp của sự kiện hay của nơi nhận không còn trong bản đang chạy, phát lại sẽ không có tác dụng */
    public record FailedEventView(
            UUID id, String listener, String eventType, int attempts, Instant publishedAt, boolean replayable) {}

    public record FailedEventsView(long total, List<FailedEventView> items) {}

    private final FailedEventStore store;

    ListFailedEventsUseCase(FailedEventStore store) {
        this.store = store;
    }

    @RequiresPermission(Permission.SETTINGS_MANAGE)
    @Transactional(readOnly = true)
    public FailedEventsView handle() {
        var items = store.findExhausted(LIMIT).stream()
                .map(row -> new FailedEventView(
                        row.id(),
                        shortListener(row.listenerId()),
                        ClassUtils.getShortName(row.eventType()),
                        row.attempts(),
                        row.publishedAt(),
                        isReplayable(row)))
                .toList();
        return new FailedEventsView(store.countExhausted(), items);
    }

    static boolean isReplayable(FailedEventStore.Row row) {
        var loader = ListFailedEventsUseCase.class.getClassLoader();
        return ClassUtils.isPresent(row.eventType(), loader)
                && ClassUtils.isPresent(listenerType(row.listenerId()), loader);
    }

    private static String listenerType(String listenerId) {
        String name = withoutArguments(listenerId);
        int method = name.lastIndexOf('.');
        return method < 0 ? name : name.substring(0, method);
    }

    private static String withoutArguments(String listenerId) {
        int arguments = listenerId.indexOf('(');
        return arguments < 0 ? listenerId : listenerId.substring(0, arguments);
    }

    /** {@code a.b.settlement.application.FactsListener.on(a.b.X)} thành {@code FactsListener.on}. */
    static String shortListener(String listenerId) {
        String name = withoutArguments(listenerId);
        int method = name.lastIndexOf('.');
        int type = method < 0 ? -1 : name.lastIndexOf('.', method - 1);
        return name.substring(type + 1);
    }
}
