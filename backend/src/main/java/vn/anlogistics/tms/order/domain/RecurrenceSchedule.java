package vn.anlogistics.tms.order.domain;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Lịch lặp của mẫu đơn định kỳ (ORD-06, Đ-49): các ngày lấy hàng nằm trong khoảng hiệu lực, đúng thứ trong tuần, trừ
 * ngày bỏ qua. Ngày là ngày lịch giờ Việt Nam, không áp giờ cắt ngày nghiệp vụ.
 *
 * @param weekdays 1 = Thứ Hai … 7 = Chủ nhật ({@link java.time.DayOfWeek#getValue()})
 */
public record RecurrenceSchedule(
        Set<Integer> weekdays,
        LocalDate validFrom,
        @Nullable LocalDate validTo,
        Set<LocalDate> skipDates) {

    /** Các ngày lấy hàng trong {@code [from, to]} (gồm hai đầu), tăng dần, không trùng. */
    public List<LocalDate> pickupDates(LocalDate from, LocalDate to) {
        LocalDate start = from.isBefore(validFrom) ? validFrom : from;
        LocalDate end = validTo != null && validTo.isBefore(to) ? validTo : to;
        List<LocalDate> dates = new ArrayList<>();
        for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {
            if (weekdays.contains(day.getDayOfWeek().getValue()) && !skipDates.contains(day)) {
                dates.add(day);
            }
        }
        return dates;
    }
}
