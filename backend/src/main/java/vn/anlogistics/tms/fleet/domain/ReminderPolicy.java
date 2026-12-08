package vn.anlogistics.tms.fleet.domain;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.OptionalInt;
import org.jspecify.annotations.Nullable;

/** Mốc nhắc hạn giấy tờ (BR-21). Mỗi mốc nhắc một lần; bỏ lỡ nhiều ngày thì chỉ nhắc mốc gần nhất. */
public final class ReminderPolicy {

    /** Mốc "đã hết hạn". */
    public static final int EXPIRED = 0;

    private ReminderPolicy() {}

    /**
     * @param days các mốc trước ngày hết hạn ({@code fleet.reminder_days})
     * @param lastSent mốc đã nhắc gần nhất, {@code null} nếu chưa nhắc
     * @return mốc cần nhắc hôm nay
     */
    public static OptionalInt due(
            LocalDate today, LocalDate expiresOn, List<Integer> days, @Nullable Integer lastSent) {
        long left = ChronoUnit.DAYS.between(today, expiresOn);
        OptionalInt milestone = left < 0
                ? OptionalInt.of(EXPIRED)
                : days.stream()
                        .mapToInt(Integer::intValue)
                        .filter(d -> left <= d)
                        .min();
        if (milestone.isPresent() && lastSent != null && lastSent <= milestone.getAsInt()) {
            return OptionalInt.empty();
        }
        return milestone;
    }
}
