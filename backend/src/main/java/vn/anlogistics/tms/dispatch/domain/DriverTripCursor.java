package vn.anlogistics.tms.dispatch.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/**
 * Con trỏ của {@code GET /driver/trips?since=}: thời điểm máy chủ được hỏi lần trước. Lần sau trả cả thay đổi trước
 * đó một khoảng chồng lấn, để không sót giao dịch commit muộn; máy tài xế ghi đè theo ID nên nhận lại không sao
 * (Đ-37).
 */
public record DriverTripCursor(Instant askedAt) {

    static final Duration OVERLAP = Duration.ofMinutes(2);

    public static DriverTripCursor at(Instant askedAt) {
        return new DriverTripCursor(askedAt);
    }

    public static DriverTripCursor parse(String value) {
        try {
            return new DriverTripCursor(Instant.ofEpochMilli(Long.parseLong(value)));
        } catch (NumberFormatException e) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation("since", "CURSOR_INVALID", "Con trỏ đồng bộ không hợp lệ")));
        }
    }

    public String value() {
        return Long.toString(askedAt.toEpochMilli());
    }

    public boolean covers(Instant updatedAt) {
        return !updatedAt.isBefore(askedAt.minus(OVERLAP));
    }
}
