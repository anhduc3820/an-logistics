package vn.anlogistics.tms.shared;

import java.net.URI;
import java.util.Locale;

/** Mã lỗi ổn định cho giao diện, đúng bảng ở tab 4 § Mã lỗi (docs/04-api-su-kien.md). */
public enum ErrorCode {
    MALFORMED_REQUEST(400),
    UNAUTHENTICATED(401),
    SESSION_REVOKED(401),
    FORBIDDEN(403),
    PASSWORD_CHANGE_REQUIRED(403),
    NOT_FOUND(404),
    VERSION_CONFLICT(409),
    INVALID_STATE_TRANSITION(409),
    DUPLICATE(409),
    WARNINGS_NOT_ACKNOWLEDGED(409),
    VALIDATION_FAILED(422),
    VEHICLE_NOT_ELIGIBLE(422),
    DRIVER_NOT_ELIGIBLE(422),
    PROOF_REQUIRED(422),
    PERIOD_CLOSED(422),
    PERIOD_NOT_READY(422),
    SPLIT_EXCEEDS_PARENT(422),
    REASON_REQUIRED(422),
    LAST_USER_MANAGER(422),
    APP_VERSION_UNSUPPORTED(426),
    RATE_LIMITED(429),
    INTERNAL_ERROR(500),
    SERVICE_UNAVAILABLE(503);

    private static final String TYPE_BASE = "https://tms.anlogistics.vn/errors/";

    private final int status;

    ErrorCode(int status) {
        this.status = status;
    }

    public int status() {
        return status;
    }

    /** Ví dụ ở tab 4: {@code https://tms.anlogistics.vn/errors/vehicle-not-eligible}. */
    public URI type() {
        return URI.create(TYPE_BASE + name().toLowerCase(Locale.ROOT).replace('_', '-'));
    }
}
