package vn.anlogistics.tms.order.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.order.domain.RecurringTemplate.TemplatePoint;
import vn.anlogistics.tms.order.domain.RecurringTemplate.TemplateWindow;

class RecurringTemplateTest {

    private static RecurringTemplate template(OrderType type, TemplateWindow pickupFrom) {
        var pickup = new TemplatePoint(
                (short) 1, OrderPointType.PICKUP, null, null, "Kho A", null, null, null, null, pickupFrom, null);
        var delivery = new TemplatePoint(
                (short) 2, OrderPointType.DELIVERY, null, null, "Kho B", null, null, null, null, null, null);
        return new RecurringTemplate(
                null,
                type,
                null,
                SourceChannel.OTHER,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                List.of(pickup, delivery),
                List.of());
    }

    @Test
    void windowTimeIsInVietnamTimeAndCrossesMidnightWithOffset() {
        var late = new TemplateWindow(LocalTime.of(22, 0), 1);
        // 22:00 ngày 15/12 giờ Việt Nam = 15:00Z ngày 15/12; lệch +1 ngày thì là 22:00 ngày 16/12 = 15:00Z ngày 16/12
        assertThat(late.at(LocalDate.of(2026, 12, 15))).isEqualTo(Instant.parse("2026-12-16T15:00:00Z"));
        assertThat(new TemplateWindow(LocalTime.of(5, 30), 0).at(LocalDate.of(2026, 12, 15)))
                .isEqualTo(Instant.parse("2026-12-14T22:30:00Z"));
    }

    @Test
    void BR32_rejectsReturnOrderTemplate() {
        assertThat(template(OrderType.RETURN, null).checkShape())
                .extracting("code")
                .contains("RETURN_NOT_ALLOWED");
        assertThat(template(OrderType.DELIVERY, null).checkShape()).isEmpty();
    }

    @Test
    void firstPickupMustStartOnPickupDate() {
        var bad = template(OrderType.DELIVERY, new TemplateWindow(LocalTime.of(8, 0), 1));
        assertThat(bad.checkShape()).extracting("code").contains("FIRST_PICKUP_DAY_OFFSET");
        var ok = template(OrderType.DELIVERY, new TemplateWindow(LocalTime.of(8, 0), 0));
        assertThat(ok.checkShape()).isEmpty();
    }
}
