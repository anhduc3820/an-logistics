package vn.anlogistics.tms.shared.events.identity;

import java.time.Instant;
import java.util.UUID;
import vn.anlogistics.tms.shared.events.CarriedStateEvent;

/**
 * Sự kiện tài xế rút đồng ý xử lý dữ liệu vị trí (PLT-06, BR-28, Đ-24). Có hiệu lực ngay: {@code execution} và
 * {@code tracking} ngừng ghi vị trí điện thoại kể từ thời điểm này.
 */
public record ConsentWithdrawn(
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        int schemaVersion,
        UUID userId,
        String policyVersion,
        Instant withdrawnAt)
        implements CarriedStateEvent {

    public static final int CURRENT_SCHEMA_VERSION = 1;
}
