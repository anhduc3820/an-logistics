package vn.anlogistics.tms.shared.events.execution;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.events.DomainEvent;

/** Dữ kiện phát sinh của một chuyến (Đ-08, Đ-24). Bản có {@code revision} cũ hơn thì nơi nhận bỏ qua. */
public record BillableFactsRecorded(
        UUID eventId, Instant occurredAt, UUID companyId, UUID tripId, int revision, List<Fact> facts)
        implements DomainEvent {

    public BillableFactsRecorded {
        facts = List.copyOf(facts);
    }

    public record Fact(
            @Nullable UUID orderId,
            @Nullable UUID stopId,
            String factType,
            @Nullable BigDecimal valueNumeric,
            @Nullable String valueText,
            List<String> flags) {

        public Fact {
            flags = List.copyOf(flags);
        }
    }
}
