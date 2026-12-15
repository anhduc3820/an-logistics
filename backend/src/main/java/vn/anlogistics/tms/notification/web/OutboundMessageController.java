package vn.anlogistics.tms.notification.web;

import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.notification.application.ListOutboundMessagesUseCase;
import vn.anlogistics.tms.notification.application.OutboundMessageView;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** Lịch sử thông báo đã gửi cho khách (PLT-07, tab 4 § Đơn hàng). */
@RestController
@RequestMapping("/api/v1/outbound-messages")
class OutboundMessageController {

    private final ListOutboundMessagesUseCase list;

    OutboundMessageController(ListOutboundMessagesUseCase list) {
        this.list = list;
    }

    @GetMapping
    @UseCaseEndpoint(ListOutboundMessagesUseCase.class)
    List<OutboundMessageView> list(@RequestParam UUID orderId) {
        return list.handle(orderId);
    }
}
