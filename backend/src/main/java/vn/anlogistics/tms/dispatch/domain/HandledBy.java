package vn.anlogistics.tms.dispatch.domain;

import org.jspecify.annotations.Nullable;

/** Người thực hiện bốc xếp tại điểm dừng ({@code dispatch.stops.handled_by}, tab 2 § Dữ kiện phát sinh, tab 3). */
public enum HandledBy {
    DRIVER,
    WAREHOUSE,
    HIRED;

    public static @Nullable HandledBy parse(@Nullable String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return switch (raw.trim()) {
            case "DRIVER" -> DRIVER;
            case "WAREHOUSE" -> WAREHOUSE;
            case "HIRED" -> HIRED;
            default -> null;
        };
    }
}
