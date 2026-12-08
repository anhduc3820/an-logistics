package vn.anlogistics.tms.notification.web;

import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.notification.application.ListNotificationsUseCase;
import vn.anlogistics.tms.notification.application.MarkNotificationReadUseCase;
import vn.anlogistics.tms.notification.application.NotificationView;
import vn.anlogistics.tms.shared.PageResult;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** Thông báo trong ứng dụng (PLT-03; tab 4 § Nền tảng). */
@RestController
@RequestMapping("/api/v1/notifications")
class NotificationController {

    private final ListNotificationsUseCase list;
    private final MarkNotificationReadUseCase markRead;

    NotificationController(ListNotificationsUseCase list, MarkNotificationReadUseCase markRead) {
        this.list = list;
        this.markRead = markRead;
    }

    @GetMapping
    @UseCaseEndpoint(ListNotificationsUseCase.class)
    PageResult<NotificationView> list(
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return list.handle(unreadOnly, page, size);
    }

    @PostMapping("/{id}/read")
    @UseCaseEndpoint(MarkNotificationReadUseCase.class)
    NotificationView read(@PathVariable UUID id) {
        return markRead.handle(id);
    }
}
