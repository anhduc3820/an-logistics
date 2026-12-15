package vn.anlogistics.tms.order.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.order.application.RecurringOrderGenerator.Outcome;
import vn.anlogistics.tms.order.domain.RecurrenceSchedule;
import vn.anlogistics.tms.order.infrastructure.RecurringOrderStore;
import vn.anlogistics.tms.order.infrastructure.RecurringOrderStore.RecurringRow;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;

/** ORD-06: việc nền duyệt đúng các ngày trong {@code order.recurring_lead_days} và không để một lỗi chặn cả lượt. */
class GenerateRecurringOrdersJobTest {

    // 2026-12-15 08:00 giờ Việt Nam (Thứ Ba)
    private static final Instant NOW = Instant.parse("2026-12-15T01:00:00Z");
    private static final UUID COMPANY = UUID.randomUUID();

    private final RecurringOrderStore store = mock(RecurringOrderStore.class);
    private final RecurringOrderGenerator generator = mock(RecurringOrderGenerator.class);
    private final SettingsApi settings = mock(SettingsApi.class);
    private final GenerateRecurringOrdersJob job =
            new GenerateRecurringOrdersJob(store, generator, settings, Clock.fixed(NOW, ZoneOffset.UTC));

    private static RecurringRow row(Set<Integer> weekdays) {
        return new RecurringRow(
                UUID.randomUUID(),
                COMPANY,
                "A",
                UUID.randomUUID(),
                null,
                null,
                new RecurrenceSchedule(weekdays, LocalDate.of(2026, 12, 1), null, Set.of()),
                null,
                null,
                null,
                NOW,
                NOW,
                0L);
    }

    @Test
    void BR31_leadDaysOneCoversTodayAndTomorrowOnly() {
        var row = row(Set.of(1, 2, 3, 4, 5, 6, 7));
        when(store.findActiveOverlapping(any(), any())).thenReturn(List.of(row));
        when(settings.get(COMPANY, SettingKey.ORDER_RECURRING_LEAD_DAYS)).thenReturn(1);
        when(generator.generate(eq(COMPANY), eq(row.id()), any())).thenReturn(Outcome.CREATED);

        assertThat(job.runOnce()).isEqualTo(2);

        verify(generator).generate(COMPANY, row.id(), LocalDate.of(2026, 12, 15));
        verify(generator).generate(COMPANY, row.id(), LocalDate.of(2026, 12, 16));
        verify(generator, never()).generate(COMPANY, row.id(), LocalDate.of(2026, 12, 17));
    }

    @Test
    void oneFailingPairDoesNotStopTheRest() {
        var bad = row(Set.of(1, 2, 3, 4, 5, 6, 7));
        var good = row(Set.of(1, 2, 3, 4, 5, 6, 7));
        when(store.findActiveOverlapping(any(), any())).thenReturn(List.of(bad, good));
        when(settings.get(COMPANY, SettingKey.ORDER_RECURRING_LEAD_DAYS)).thenReturn(0);
        when(generator.generate(eq(COMPANY), eq(bad.id()), any())).thenThrow(new IllegalStateException("db"));
        when(generator.generate(eq(COMPANY), eq(good.id()), any())).thenReturn(Outcome.CREATED);

        assertThat(job.runOnce()).isEqualTo(1);
    }
}
