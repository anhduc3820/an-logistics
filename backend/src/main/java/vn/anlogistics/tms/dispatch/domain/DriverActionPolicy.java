package vn.anlogistics.tms.dispatch.domain;

/**
 * Thao tác của tài xế trên chuyến có còn làm được không. Sự kiện có thể tới muộn (mất sóng): khi tiền điều kiện
 * không còn đúng thì giữ sự kiện và báo xung đột, không ghi đè (BR-16, Đ-37).
 */
public final class DriverActionPolicy {

    public enum Action {
        SEE,
        ACCEPT,
        REJECT,
        ACKNOWLEDGE
    }

    public enum Outcome {
        PERFORM,
        NOTHING_TO_DO,
        CONFLICT
    }

    private DriverActionPolicy() {}

    /** @param currentDriver người gửi đang là tài xế của chuyến */
    public static Outcome decide(Action action, TripStatus status, boolean currentDriver) {
        if (!currentDriver || status == TripStatus.DRAFT || status == TripStatus.CANCELLED) {
            return Outcome.CONFLICT;
        }
        boolean dispatched = status == TripStatus.DISPATCHED;
        return switch (action) {
            case SEE -> dispatched ? Outcome.PERFORM : Outcome.NOTHING_TO_DO;
            case ACCEPT, REJECT -> dispatched ? Outcome.PERFORM : Outcome.CONFLICT;
            case ACKNOWLEDGE -> Outcome.NOTHING_TO_DO;
        };
    }
}
