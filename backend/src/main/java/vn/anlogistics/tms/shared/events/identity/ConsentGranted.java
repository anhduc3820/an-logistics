package vn.anlogistics.tms.shared.events.identity;

import java.time.Instant;
import java.util.UUID;
import vn.anlogistics.tms.shared.events.CarriedStateEvent;

/**
 * Sự kiện tài xế đồng ý xử lý dữ liệu vị trí (PLT-06, BR-28, Đ-24). Mang đủ dữ liệu để {@code execution} và
 * {@code tracking} dựng bảng tra cứu đồng ý mà không cần gọi {@code identity}.
 */
public record ConsentGranted(
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        int schemaVersion,
        UUID userId,
        String policyVersion,
        Instant grantedAt)
        implements CarriedStateEvent {

    public static final int CURRENT_SCHEMA_VERSION = 1;
}
