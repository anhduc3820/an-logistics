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
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.masterdata.MasterdataApi;
import vn.anlogistics.tms.order.application.RecurringOrderGenerator.Outcome;
import vn.anlogistics.tms.order.domain.OrderPointType;
import vn.anlogistics.tms.order.domain.OrderType;
import vn.anlogistics.tms.order.domain.RecurrenceSchedule;
import vn.anlogistics.tms.order.domain.RecurringTemplate;
import vn.anlogistics.tms.order.domain.RecurringTemplate.TemplatePoint;
import vn.anlogistics.tms.order.domain.RecurringTemplate.TemplateWindow;
import vn.anlogistics.tms.order.domain.SourceChannel;
import vn.anlogistics.tms.order.infrastructure.RecurringOrderStore;
import vn.anlogistics.tms.order.infrastructure.RecurringOrderStore.RecurringRow;
import vn.anlogistics.tms.order.infrastructure.RecurringOrderStore.RunRow;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.IdGenerator;

/** ORD-06: BR-31 (một mẫu một ngày một đơn) và BR-32 (điều kiện không sinh, lỗi ghi vào lần chạy). */
class RecurringOrderGeneratorTest {

    // 2026-12-16 là Thứ Tư
    private static final LocalDate DAY = LocalDate.of(2026, 12, 16);
    private static final UUID COMPANY = UUID.randomUUID();
    private static final UUID RECURRING = UUID.randomUUID();
    private static final UUID RUN = UUID.randomUUID();
    private static final UUID USER = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-15T01:00:00Z");

    private final RecurringOrderStore store = mock(RecurringOrderStore.class);
    private final OrderCreationService creation = mock(OrderCreationService.class);
    private final MasterdataApi masterdata = mock(MasterdataApi.class);
    private RecurringOrderGenerator generator;

    @BeforeEach
    void setUp() {
        generator = new RecurringOrderGenerator(
                store, creation, masterdata, mock(IdGenerator.class), Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static RecurringRow row(
            Set<Integer> weekdays,
            LocalDate from,
            LocalDate to,
            Set<LocalDate> skips,
            UUID contractId,
            Instant pausedAt,
            Instant archivedAt) {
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
                (short) 2, OrderPointType.DELIVERY, null, null, "Kho B", null, null, null, null, null, null);
        var template = new RecurringTemplate(
                null,
                OrderType.DELIVERY,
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
        return new RecurringRow(
                RECURRING,
                COMPANY,
                "Tuyến A",
                UUID.randomUUID(),
                contractId,
                template,
                new RecurrenceSchedule(weekdays, from, to, skips),
                pausedAt,
                archivedAt,
                USER,
                NOW,
                NOW,
                0L);
    }

    private RecurringRow activeRow() {
        return row(Set.of(3), LocalDate.of(2026, 12, 1), null, Set.of(), null, null, null);
    }

    private void givenRun(UUID orderId, String error) {
        when(store.lockRun(RECURRING, DAY)).thenReturn(Optional.of(new RunRow(RUN, RECURRING, DAY, orderId, error)));
    }

    private static OrderViews.OrderDetailView createdOrder(UUID orderId) {
        var view = mock(OrderViews.OrderDetailView.class);
        var summary = mock(OrderViews.OrderSummaryView.class);
        when(summary.id()).thenReturn(orderId);
        when(view.order()).thenReturn(summary);
        return view;
    }

    @Test
    void BR31_firstRunCreatesOneOrderAndLinksRun() {
        var orderId = UUID.randomUUID();
        when(store.find(COMPANY, RECURRING)).thenReturn(Optional.of(activeRow()));
        givenRun(null, null);
        var view = createdOrder(orderId);
        when(creation.create(eq(COMPANY), eq(USER), any())).thenReturn(view);

        assertThat(generator.generate(COMPANY, RECURRING, DAY)).isEqualTo(Outcome.CREATED);

        verify(store).markRunCreated(RUN, orderId, NOW);
    }

    @Test
    void BR31_secondRunSameDayCreatesNoSecondOrder() {
        when(store.find(COMPANY, RECURRING)).thenReturn(Optional.of(activeRow()));
        givenRun(UUID.randomUUID(), null);

        assertThat(generator.generate(COMPANY, RECURRING, DAY)).isEqualTo(Outcome.ALREADY_GENERATED);

        verify(creation, never()).create(any(), any(), any());
    }

    @Test
    void BR32_pausedTemplateGeneratesNothing() {
        when(store.find(COMPANY, RECURRING))
                .thenReturn(Optional.of(row(Set.of(3), DAY.minusDays(15), null, Set.of(), null, NOW, null)));
        assertThat(generator.generate(COMPANY, RECURRING, DAY)).isEqualTo(Outcome.NOT_DUE);
        verify(store, never()).reserveRun(any(), any(), any(), any(), any());
    }

    @Test
    void BR32_archivedTemplateGeneratesNothing() {
        when(store.find(COMPANY, RECURRING))
                .thenReturn(Optional.of(row(Set.of(3), DAY.minusDays(15), null, Set.of(), null, null, NOW)));
        assertThat(generator.generate(COMPANY, RECURRING, DAY)).isEqualTo(Outcome.NOT_DUE);
        verify(creation, never()).create(any(), any(), any());
    }

    @Test
    void BR32_outsideValidRangeGeneratesNothing() {
        when(store.find(COMPANY, RECURRING))
                .thenReturn(Optional.of(row(Set.of(3), DAY.plusDays(7), null, Set.of(), null, null, null)));
        assertThat(generator.generate(COMPANY, RECURRING, DAY)).isEqualTo(Outcome.NOT_DUE);
    }

    @Test
    void BR32_skipDateGeneratesNothing() {
        when(store.find(COMPANY, RECURRING))
                .thenReturn(Optional.of(row(Set.of(3), DAY.minusDays(15), null, Set.of(DAY), null, null, null)));
        assertThat(generator.generate(COMPANY, RECURRING, DAY)).isEqualTo(Outcome.NOT_DUE);
    }

    @Test
    void BR32_wrongWeekdayGeneratesNothing() {
        when(store.find(COMPANY, RECURRING))
                .thenReturn(Optional.of(row(Set.of(1), DAY.minusDays(15), null, Set.of(), null, null, null)));
        assertThat(generator.generate(COMPANY, RECURRING, DAY)).isEqualTo(Outcome.NOT_DUE);
    }

    @Test
    void BR32_expiredContractRecordsErrorAndCreatesNoOrder() {
        var contract = UUID.randomUUID();
        when(store.find(COMPANY, RECURRING))
                .thenReturn(Optional.of(row(Set.of(3), DAY.minusDays(15), null, Set.of(), contract, null, null)));
        givenRun(null, null);
        when(masterdata.contractActiveOn(COMPANY, contract, DAY)).thenReturn(false);

        assertThat(generator.generate(COMPANY, RECURRING, DAY)).isEqualTo(Outcome.FAILED);

        verify(store).markRunFailed(RUN, "CONTRACT_EXPIRED", NOW);
        verify(creation, never()).create(any(), any(), any());
    }

    @Test
    void BR32_generatedOrderGoesThroughBR01BR02AndErrorIsRecorded() {
        when(store.find(COMPANY, RECURRING)).thenReturn(Optional.of(activeRow()));
        givenRun(null, null);
        when(creation.create(eq(COMPANY), eq(USER), any()))
                .thenThrow(new BusinessRuleViolation(
                        ErrorCode.VALIDATION_FAILED,
                        List.of(new FieldViolation("points", "PICKUP_REQUIRED", "Thiếu điểm lấy"))));

        assertThat(generator.generate(COMPANY, RECURRING, DAY)).isEqualTo(Outcome.FAILED);

        verify(store).markRunFailed(RUN, "PICKUP_REQUIRED", NOW);
        verify(store, never()).markRunCreated(any(), any(), any());
    }

    @Test
    void BR32_retryUpdatesSameRunRowAfterFix() {
        var orderId = UUID.randomUUID();
        when(store.find(COMPANY, RECURRING)).thenReturn(Optional.of(activeRow()));
        givenRun(null, "PICKUP_REQUIRED");
        var view = createdOrder(orderId);
        when(creation.create(eq(COMPANY), eq(USER), any())).thenReturn(view);

        assertThat(generator.generate(COMPANY, RECURRING, DAY)).isEqualTo(Outcome.CREATED);

        verify(store).markRunCreated(RUN, orderId, NOW);
    }
}
