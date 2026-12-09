package vn.anlogistics.tms.shared;

import java.util.Set;
import java.util.UUID;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** Các kết nối SSE đang mở trên máy này; cài đặt ở {@code shared.infrastructure.SseHub}. */
public interface SseSubscriptions {

    /** Mở kết nối cho người của {@code companyId}, chỉ nhận các loại tin {@code types} mà họ có quyền xem. */
    SseEmitter open(UUID companyId, Set<SseMessage.Type> types);

    /** Gửi {@code heartbeat} cho mọi kết nối của máy này, giữ kết nối qua proxy (tab 4). */
    void heartbeat();
}
