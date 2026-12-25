package vn.anlogistics.tms.dispatch.domain;

import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;

/** Máy trạng thái chuyến (tab 2 § Chuyến). Hàm thuần. */
public final class Trip {

    private Trip() {}

    /**
     * Trạng thái sau khi chuyển; chuyển không có trong sơ đồ ném {@code INVALID_STATE_TRANSITION}. Chuyến thuê ngoài
     * bỏ qua {@code DISPATCHED} và {@code ACCEPTED}: "Gửi" đưa thẳng sang
     * {@code IN_PROGRESS} (Đ-42).
     */
    public static TripStatus apply(TripStatus from, TripKind kind, TripTransition transition) {
        boolean own = kind == TripKind.OWN;
        return switch (transition) {
            case TripTransition.Dispatch t ->
                move(from == TripStatus.DRAFT, own ? TripStatus.DISPATCHED : TripStatus.IN_PROGRESS);
            case TripTransition.Recall t -> move(own && from == TripStatus.DISPATCHED, TripStatus.DRAFT);
            case TripTransition.Reject t -> move(own && from == TripStatus.DISPATCHED, TripStatus.DRAFT);
            case TripTransition.Accept t -> move(own && from == TripStatus.DISPATCHED, TripStatus.ACCEPTED);
            case TripTransition.Start t ->
                move(from == (own ? TripStatus.ACCEPTED : TripStatus.DRAFT), TripStatus.IN_PROGRESS);
            case TripTransition.StartWithoutAccept t ->
                move(own && from == TripStatus.DISPATCHED, TripStatus.IN_PROGRESS);
            case TripTransition.Transfer t -> move(from == TripStatus.IN_PROGRESS, TripStatus.TRANSFERRED);
            case TripTransition.Complete t ->
                move(from == TripStatus.IN_PROGRESS || from == TripStatus.TRANSFERRED, TripStatus.COMPLETED);
            case TripTransition.Cancel t -> move(isCancellable(from, own), TripStatus.CANCELLED);
        };
    }

    /** {@code TRANSFERRED} không huỷ được (Đ-04). */
    private static boolean isCancellable(TripStatus from, boolean own) {
        return switch (from) {
            case DRAFT, IN_PROGRESS -> true;
            case DISPATCHED, ACCEPTED -> own;
            case TRANSFERRED, COMPLETED, CANCELLED -> false;
        };
    }

    private static TripStatus move(boolean allowed, TripStatus to) {
        if (!allowed) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION);
        }
        return to;
    }
}
