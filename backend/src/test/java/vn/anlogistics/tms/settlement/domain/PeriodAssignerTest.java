package vn.anlogistics.tms.settlement.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.masterdata.MasterdataApi;
import vn.anlogistics.tms.masterdata.domain.PeriodCalculator;
import vn.anlogistics.tms.masterdata.domain.PeriodType;

class PeriodAssignerTest {

    private static final LocalTime CUTOFF = LocalTime.of(4, 0);

    private static final PeriodAssigner.PeriodBoundsCalculator CALCULATOR = (date, type, anchor) -> {
        var b = PeriodCalculator.periodContaining(date, PeriodType.parse(type), anchor);
        return new MasterdataApi.PeriodBounds(b.start(), b.end());
    };

    @Test
    void BR23_assignsByLastDeliveryDateVietnamTime() {
        // 2026-11-30T23:30:00Z = 2026-12-01T06:30:00+07:00 -> thuộc kỳ tháng 12/2026
        var dates = new PeriodAssigner.AssignmentDates(
                Instant.parse("2026-11-30T23:30:00Z"),
                Instant.parse("2026-11-30T10:00:00Z"),
                null,
                false,
                Instant.parse("2026-11-30T23:35:00Z"));
        var rule = PeriodAssigner.PeriodRule.fromDefaults("MONTH", "LAST_DELIVERY_DONE");

        var assigned = PeriodAssigner.assign(dates, rule, CALCULATOR, p -> false, CUTOFF);

        assertThat(assigned.awaitingPaperwork()).isFalse();
        assertThat(assigned.lateEntry()).isFalse();
        assertThat(assigned.period())
                .isEqualTo(new MasterdataApi.PeriodBounds(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)));
    }

    @Test
    void BR23_lastNightOfMonthStaysInPeriod() {
        // giao lúc 01:30 ngày 01/01 giờ Việt Nam: ca đêm của ngày 31/12
        var dates = new PeriodAssigner.AssignmentDates(
                Instant.parse("2026-12-31T18:30:00Z"), null, null, false, Instant.parse("2026-12-31T18:35:00Z"));
        var rule = PeriodAssigner.PeriodRule.fromDefaults("MONTH", "LAST_DELIVERY_DONE");

        var assigned = PeriodAssigner.assign(dates, rule, CALCULATOR, p -> false, CUTOFF);

        assertThat(assigned.period())
                .isEqualTo(new MasterdataApi.PeriodBounds(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)));
    }

    @Test
    void BR23_usesContractCutoffDay() {
        var contract = new MasterdataApi.ContractPeriodRule(
                UUID.randomUUID(), UUID.randomUUID(), "MONTH", (short) 26, "LAST_DELIVERY_DONE", "STANDARD");
        var rule = PeriodAssigner.PeriodRule.fromContract(contract);

        var nov27 = new PeriodAssigner.AssignmentDates(
                Instant.parse("2026-11-27T03:00:00Z"), null, null, false, Instant.parse("2026-11-27T03:05:00Z"));
        var assignedAfterCutoff = PeriodAssigner.assign(nov27, rule, CALCULATOR, p -> false, CUTOFF);
        assertThat(assignedAfterCutoff.period())
                .isEqualTo(new MasterdataApi.PeriodBounds(LocalDate.of(2026, 11, 26), LocalDate.of(2026, 12, 25)));
        assertThat(assignedAfterCutoff.lateEntry()).isFalse();

        var nov25 = new PeriodAssigner.AssignmentDates(
                Instant.parse("2026-11-25T10:00:00Z"), null, null, false, Instant.parse("2026-11-25T10:05:00Z"));
        var assignedOnEndDay = PeriodAssigner.assign(nov25, rule, CALCULATOR, p -> false, CUTOFF);
        assertThat(assignedOnEndDay.period())
                .isEqualTo(new MasterdataApi.PeriodBounds(LocalDate.of(2026, 10, 26), LocalDate.of(2026, 11, 25)));
    }

    @Test
    void BR23_closedPeriodGoesToNextWithLateEntry() {
        var nov = new MasterdataApi.PeriodBounds(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));
        var dec = new MasterdataApi.PeriodBounds(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));
        var closed = Set.of(nov, dec);

        var dates = new PeriodAssigner.AssignmentDates(
                Instant.parse("2026-11-15T08:00:00Z"), null, null, false, Instant.parse("2026-11-15T08:05:00Z"));
        var rule = PeriodAssigner.PeriodRule.fromDefaults("MONTH", "LAST_DELIVERY_DONE");

        var assigned = PeriodAssigner.assign(dates, rule, CALCULATOR, closed::contains, CUTOFF);

        assertThat(assigned.lateEntry()).isTrue();
        assertThat(assigned.period())
                .isEqualTo(new MasterdataApi.PeriodBounds(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 31)));
    }

    @Test
    void BR23_noContractUsesDefaultSettings() {
        var dates = new PeriodAssigner.AssignmentDates(
                Instant.parse("2026-11-18T08:00:00Z"),
                Instant.parse("2026-11-14T08:00:00Z"),
                null,
                false,
                Instant.parse("2026-11-18T08:05:00Z"));
        var rule = PeriodAssigner.PeriodRule.fromDefaults("SEMI_MONTH", "FIRST_PICKUP_DONE");

        var assigned = PeriodAssigner.assign(dates, rule, CALCULATOR, p -> false, CUTOFF);

        // Lấy hàng ngày 14/11 -> kỳ nửa đầu tháng 1..15/11 (dù giao xong 18/11)
        assertThat(assigned.period())
                .isEqualTo(new MasterdataApi.PeriodBounds(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 15)));
        assertThat(assigned.lateEntry()).isFalse();
    }

    @Test
    void BR23_paperworkReceivedWaitsWhenPendingAndAssignsWhenReceived() {
        var contract = new MasterdataApi.ContractPeriodRule(
                UUID.randomUUID(), UUID.randomUUID(), "MONTH", (short) 1, "PAPERWORK_RECEIVED", "STANDARD");
        var rule = PeriodAssigner.PeriodRule.fromContract(contract);

        var pending = new PeriodAssigner.AssignmentDates(
                Instant.parse("2026-11-28T09:00:00Z"), null, null, false, Instant.parse("2026-11-28T09:05:00Z"));
        var waiting = PeriodAssigner.assign(pending, rule, CALCULATOR, p -> false, CUTOFF);
        assertThat(waiting.awaitingPaperwork()).isTrue();
        assertThat(waiting.period()).isNull();
        assertThat(waiting.lateEntry()).isFalse();

        // Văn phòng nhận chứng từ lúc 02/12/2026 -> vào kỳ tháng 12
        var received = new PeriodAssigner.AssignmentDates(
                Instant.parse("2026-11-28T09:00:00Z"),
                null,
                Instant.parse("2026-12-02T03:00:00Z"),
                false,
                Instant.parse("2026-11-28T09:05:00Z"));
        var assigned = PeriodAssigner.assign(received, rule, CALCULATOR, p -> false, CUTOFF);
        assertThat(assigned.awaitingPaperwork()).isFalse();
        assertThat(assigned.period())
                .isEqualTo(new MasterdataApi.PeriodBounds(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)));

        // Đơn không yêu cầu chứng từ gốc (NOT_REQUIRED) thì rơi về ngày giao cuối
        var notRequired = new PeriodAssigner.AssignmentDates(
                Instant.parse("2026-11-28T09:00:00Z"), null, null, true, Instant.parse("2026-11-28T09:05:00Z"));
        var fallback = PeriodAssigner.assign(notRequired, rule, CALCULATOR, p -> false, CUTOFF);
        assertThat(fallback.period())
                .isEqualTo(new MasterdataApi.PeriodBounds(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)));
    }
}
