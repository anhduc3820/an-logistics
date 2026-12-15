package vn.anlogistics.tms.order.application;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.TreeSet;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.order.domain.RecurrenceSchedule;
import vn.anlogistics.tms.order.domain.RecurringTemplate;
import vn.anlogistics.tms.order.infrastructure.RecurringOrderStore.RecurringRow;
import vn.anlogistics.tms.order.infrastructure.RecurringOrderStore.RunRow;

/** Dạng trả về của các use case mẫu đơn định kỳ (ORD-06). */
public final class RecurringViews {

    private RecurringViews() {}

    /** Dữ liệu người dùng gửi khi tạo hoặc sửa mẫu. */
    public record RecurringInput(
            String name,
            UUID customerId,
            @Nullable UUID contractId,
            RecurringTemplate template,
            List<Integer> weekdays,
            LocalDate validFrom,
            @Nullable LocalDate validTo,
            List<LocalDate> skipDates) {

        public RecurrenceSchedule toSchedule() {
            return new RecurrenceSchedule(new TreeSet<>(weekdays), validFrom, validTo, new TreeSet<>(skipDates));
        }
    }

    public enum Status {
        ACTIVE,
        PAUSED,
        ARCHIVED
    }

    /** Một ngày lấy hàng của mẫu và kết quả lần chạy (đơn đã sinh hoặc mã lỗi). */
    public record RunView(
            LocalDate pickupDate,
            @Nullable UUID orderId,
            @Nullable String errorCode) {

        static RunView from(RunRow r) {
            return new RunView(r.pickupDate(), r.orderId(), r.errorCode());
        }
    }

    public record RecurringOrderView(
            UUID id,
            String name,
            UUID customerId,
            @Nullable UUID contractId,
            RecurringTemplate template,
            List<Integer> weekdays,
            LocalDate validFrom,
            @Nullable LocalDate validTo,
            List<LocalDate> skipDates,
            Status status,
            @Nullable Instant pausedAt,
            @Nullable Instant archivedAt,
            @Nullable RunView openError,
            List<RunView> recentRuns,
            long version) {

        static RecurringOrderView of(RecurringRow r, @Nullable RunRow openError, List<RunRow> recentRuns) {
            Status status =
                    r.archivedAt() != null ? Status.ARCHIVED : r.pausedAt() != null ? Status.PAUSED : Status.ACTIVE;
            return new RecurringOrderView(
                    r.id(),
                    r.name(),
                    r.customerId(),
                    r.contractId(),
                    r.template(),
                    r.schedule().weekdays().stream().sorted().toList(),
                    r.schedule().validFrom(),
                    r.schedule().validTo(),
                    r.schedule().skipDates().stream().sorted().toList(),
                    status,
                    r.pausedAt(),
                    r.archivedAt(),
                    openError == null ? null : RunView.from(openError),
                    recentRuns.stream().map(RunView::from).toList(),
                    r.version());
        }
    }

    /** Các ngày sắp sinh đơn của một mẫu (GET /recurring-orders/{id}/preview). */
    public record PreviewView(List<PreviewDay> days, List<RunView> recentErrors) {}

    public record PreviewDay(
            LocalDate pickupDate,
            @Nullable UUID orderId,
            @Nullable String errorCode) {}
}
