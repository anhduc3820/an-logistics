package vn.anlogistics.tms.settlement.application;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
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
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import vn.anlogistics.tms.settlement.domain.DiscrepancyStatus;
import vn.anlogistics.tms.settlement.domain.VersionDiff.FieldChange;
import vn.anlogistics.tms.settlement.domain.VersionDiff.LateChanges;
import vn.anlogistics.tms.settlement.infrastructure.PeriodDiscrepancyStore;
import vn.anlogistics.tms.settlement.infrastructure.PeriodDiscrepancyStore.DiscrepancyRow;
import vn.anlogistics.tms.settlement.infrastructure.StatementStore;
import vn.anlogistics.tms.shared.events.DomainEvent;
import vn.anlogistics.tms.shared.events.settlement.PeriodDiscrepancyDetected;

/** EP-013-R01: hai thay đổi chỉ nêu tên trường vẫn được phân biệt bằng dấu vân tay của dòng (BR-24, Đ-68). */
class PeriodDiscrepancyRecorderTest {

    private static final UUID COMPANY = UUID.randomUUID();
    private static final UUID PERIOD = UUID.randomUUID();
    private static final UUID ORDER = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-25T03:00:00Z");
    private static final List<FieldChange> HIDDEN = List.of(new FieldChange("recipientName", null, null));

    private final PeriodDiscrepancyStore store = mock(PeriodDiscrepancyStore.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final StatementStore.PeriodRow period = mock(StatementStore.PeriodRow.class);
    private final DomainEvent source = new PeriodDiscrepancyDetected(
            UUID.randomUUID(), NOW, COMPANY, PERIOD, ORDER, LocalDate.EPOCH, LocalDate.EPOCH);
    private final PeriodDiscrepancyRecorder recorder =
            new PeriodDiscrepancyRecorder(store, UUID::randomUUID, Clock.fixed(NOW, ZoneOffset.UTC), events);

    @BeforeEach
    void setUp() {
        when(period.id()).thenReturn(PERIOD);
        when(period.companyId()).thenReturn(COMPANY);
        when(period.currentVersion()).thenReturn(1);
        when(store.findOpen(COMPANY, PERIOD, ORDER)).thenReturn(Optional.empty());
        when(store.findLastIgnored(COMPANY, PERIOD, 1, ORDER)).thenReturn(Optional.empty());
    }

    @Test
    void BR24_anotherChangeThanTheIgnoredOneOpensANewRow() {
        when(store.findLastIgnored(COMPANY, PERIOD, 1, ORDER))
                .thenReturn(Optional.of(row(DiscrepancyStatus.IGNORED, "one")));

        recorder.record(period, ORDER, new LateChanges(HIDDEN, "one"), source);
        verify(store, never()).insert(any(), any(), any(), anyInt(), any(), any(), anyString(), any(), any());

        var other = new LateChanges(HIDDEN, "two");
        recorder.record(period, ORDER, other, source);
        verify(store).insert(any(), eq(COMPANY), eq(PERIOD), eq(1), eq(ORDER), any(), anyString(), eq(other), eq(NOW));
    }

    @Test
    void BR24_openRowGetsANewVersionWhenOnlyAHiddenValueChanges() {
        var open = row(DiscrepancyStatus.OPEN, "one");
        when(store.findOpen(COMPANY, PERIOD, ORDER)).thenReturn(Optional.of(open));

        recorder.record(period, ORDER, new LateChanges(HIDDEN, "one"), source);
        verify(store, never()).updateChanges(any(), any(), any(), anyString(), any(), any());

        var other = new LateChanges(HIDDEN, "two");
        recorder.record(period, ORDER, other, source);
        verify(store).updateChanges(eq(COMPANY), eq(open.id()), any(), anyString(), eq(other), eq(NOW));
    }

    private static DiscrepancyRow row(DiscrepancyStatus status, String checksum) {
        return new DiscrepancyRow(
                UUID.randomUUID(),
                PERIOD,
                1,
                ORDER,
                HIDDEN,
                checksum,
                NOW,
                status,
                null,
                null,
                null,
                0,
                UUID.randomUUID(),
                LocalDate.EPOCH,
                LocalDate.EPOCH,
                "DH-1");
    }
}
