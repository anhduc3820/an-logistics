package vn.anlogistics.tms.order.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.masterdata.MasterdataApi;
import vn.anlogistics.tms.order.domain.OrderPointType;
import vn.anlogistics.tms.order.domain.OrderType;
import vn.anlogistics.tms.order.domain.RecurringTemplate;
import vn.anlogistics.tms.order.domain.RecurringTemplate.TemplatePoint;
import vn.anlogistics.tms.order.domain.RecurringTemplate.TemplateWindow;
import vn.anlogistics.tms.order.domain.SourceChannel;
import vn.anlogistics.tms.shared.BusinessRuleViolation;

class RecurringOrderSupportTest {

    private static RecurringTemplate template(OrderType type, boolean withDelivery) {
        var pickup = new TemplatePoint(
                (short) 1,
                OrderPointType.PICKUP,
                null,
                null,
                "Kho A",
                null,
                null,
                null,
                null,
                new TemplateWindow(LocalTime.of(8, 0), 0),
                new TemplateWindow(LocalTime.of(10, 0), 0));
        var delivery = new TemplatePoint(
                (short) 2,
                OrderPointType.DELIVERY,
                null,
                null,
                "Kho B",
                null,
                null,
                null,
                null,
                new TemplateWindow(LocalTime.of(1, 0), 1),
                null);
        return new RecurringTemplate(
                null,
                type,
                null,
                SourceChannel.PHONE,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                withDelivery ? List.of(pickup, delivery) : List.of(pickup),
                List.of());
    }

    private static RecurringViews.RecurringInput input(RecurringTemplate t, List<Integer> weekdays, String name) {
        return new RecurringViews.RecurringInput(
                name, UUID.randomUUID(), null, t, weekdays, LocalDate.of(2026, 12, 16), null, List.of());
    }

    @Test
    void commandResolvesWindowsForThePickupDateWithDayOffset() {
        var cmd = RecurringOrderSupport.toCommand(
                UUID.randomUUID(), null, template(OrderType.DELIVERY, true), LocalDate.of(2026, 12, 16));
        assertThat(cmd.points().get(0).windowFrom()).isEqualTo(Instant.parse("2026-12-16T01:00:00Z"));
        assertThat(cmd.points().get(0).windowTo()).isEqualTo(Instant.parse("2026-12-16T03:00:00Z"));
        // 01:00 ngày sau giờ Việt Nam = 18:00Z cùng ngày lấy hàng
        assertThat(cmd.points().get(1).windowFrom()).isEqualTo(Instant.parse("2026-12-16T18:00:00Z"));
        assertThat(cmd.points().get(1).windowTo()).isNull();
    }

    @Test
    void BR32_definitionRejectsEmptyWeekdaysBlankNameAndBadRange() {
        var masterdata = mock(MasterdataApi.class);
        assertThatThrownBy(() -> RecurringOrderSupport.validateDefinition(
                        masterdata, UUID.randomUUID(), input(template(OrderType.DELIVERY, true), List.of(), " ")))
                .isInstanceOf(BusinessRuleViolation.class)
                .satisfies(e -> assertThat(((BusinessRuleViolation) e).details())
                        .extracting("code")
                        .contains("REQUIRED", "INVALID_WEEKDAYS"));
        var reversed = new RecurringViews.RecurringInput(
                "A",
                UUID.randomUUID(),
                null,
                template(OrderType.DELIVERY, true),
                List.of(1),
                LocalDate.of(2026, 12, 16),
                LocalDate.of(2026, 12, 1),
                List.of());
        assertThatThrownBy(() -> RecurringOrderSupport.validateDefinition(masterdata, UUID.randomUUID(), reversed))
                .isInstanceOf(BusinessRuleViolation.class);
    }

    @Test
    void BR32_definitionRunsSameChecksAsManualOrder_BR01_BR02() {
        var masterdata = mock(MasterdataApi.class);
        when(masterdata.customerExists(any(), any())).thenReturn(true);
        var company = UUID.randomUUID();
        // thiếu điểm giao: BR-02
        assertThatThrownBy(() -> RecurringOrderSupport.validateDefinition(
                        masterdata, company, input(template(OrderType.DELIVERY, false), List.of(1), "A")))
                .isInstanceOf(BusinessRuleViolation.class);
        // đủ điểm: qua
        RecurringOrderSupport.validateDefinition(
                masterdata, company, input(template(OrderType.DELIVERY, true), List.of(1), "A"));
    }
}
