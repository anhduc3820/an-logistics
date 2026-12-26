package vn.anlogistics.tms.settlement.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.function.UnaryOperator;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import vn.anlogistics.tms.settlement.domain.PeriodReadiness.Code;
import vn.anlogistics.tms.settlement.domain.PeriodReadiness.Line;
import vn.anlogistics.tms.settlement.domain.PeriodReadiness.Severity;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/** TC-404-U1, TC-405-U1, TC-407-U1: việc còn dở của kỳ và điều kiện chốt (BR-24, Đ-71). */
class PeriodReadinessTest {

    private static final LocalDate END = LocalDate.of(2026, 11, 30);
    private static final LocalDate AFTER = LocalDate.of(2026, 12, 1);

    /** Dòng không vướng gì; từng kiểm thử đổi đúng một điểm. */
    private record Spec(
            String orderStatus,
            @Nullable String currentStatus,
            @Nullable String paperwork,
            boolean handledByMissing,
            boolean tripOpen,
            boolean anomaly,
            boolean correction,
            boolean discrepancy) {

        static final Spec CLEAN = new Spec("DONE", "DONE", "RECEIVED_BY_OFFICE", false, false, false, false, false);

        Spec status(String line, @Nullable String current) {
            return new Spec(line, current, paperwork, handledByMissing, tripOpen, anomaly, correction, discrepancy);
        }

        Spec paper(@Nullable String status) {
            return new Spec(
                    orderStatus, currentStatus, status, handledByMissing, tripOpen, anomaly, correction, discrepancy);
        }

        Line line(int n) {
            return new Line(
                    new UUID(0, n),
                    "DH-" + n,
                    orderStatus,
                    currentStatus,
                    paperwork,
                    handledByMissing,
                    tripOpen,
                    anomaly,
                    correction,
                    discrepancy);
        }
    }

    private static PeriodReadiness assess(UnaryOperator<Spec> change) {
        return PeriodReadiness.assess(
                END,
                AFTER,
                0,
                List.of(Spec.CLEAN.line(1), change.apply(Spec.CLEAN).line(2)));
    }

    private static void assertOnly(PeriodReadiness readiness, Code code) {
        assertThat(readiness.findings()).singleElement().satisfies(f -> {
            assertThat(f.code()).isEqualTo(code);
            assertThat(f.severity()).isEqualTo(Severity.WARNING);
            assertThat(f.count()).isEqualTo(1);
            assertThat(f.orders()).containsExactly(new PeriodReadiness.OrderRef(new UUID(0, 2), "DH-2"));
        });
    }

    @Test
    void BR24_cleanPeriodHasNoFindingAndCloses() {
        var clean = assess(UnaryOperator.identity());
        assertThat(clean.findings()).isEmpty();
        assertThat(clean.assertCanClose(List.of())).isEmpty();
    }

    @Test
    void BR24_unprocessedEventsBlockEvenWhenAcknowledged() {
        var readiness = PeriodReadiness.assess(END, AFTER, 3, List.of());
        assertThat(readiness.findings()).singleElement().satisfies(f -> {
            assertThat(f.code()).isEqualTo(Code.EVENTS_UNPROCESSED);
            assertThat(f.severity()).isEqualTo(Severity.BLOCKER);
            assertThat(f.count()).isEqualTo(3);
        });
        assertRefused(readiness, List.of("EVENTS_UNPROCESSED"), ErrorCode.PERIOD_NOT_READY, "EVENTS_UNPROCESSED");
    }

    @Test
    void BR24_periodIsOverOnlyOnTheDayAfterItsEnd() {
        assertThat(PeriodReadiness.assess(END, END, 0, List.of()).findings())
                .singleElement()
                .satisfies(f -> {
                    assertThat(f.code()).isEqualTo(Code.PERIOD_NOT_ENDED);
                    assertThat(f.periodEnd()).isEqualTo(END);
                });
        assertThat(PeriodReadiness.assess(END, AFTER, 0, List.of()).findings()).isEmpty();
    }

    @Test
    void BR24_oneFindingPerKindOfUnfinishedWork() {
        assertOnly(
                assess(s -> new Spec("DONE", "DONE", s.paperwork(), true, false, false, false, false)),
                Code.HANDLED_BY_MISSING);
        assertOnly(
                assess(s -> new Spec("DONE", "DONE", s.paperwork(), false, true, false, false, false)),
                Code.TRIP_NOT_COMPLETED);
        assertOnly(
                assess(s -> new Spec("DONE", "DONE", s.paperwork(), false, false, true, false, false)),
                Code.TRIP_DATA_ANOMALY);
        assertOnly(
                assess(s -> new Spec("DONE", "DONE", s.paperwork(), false, false, false, true, false)),
                Code.CORRECTION_PENDING);
        assertOnly(
                assess(s -> new Spec("DONE", "DONE", s.paperwork(), false, false, false, false, true)),
                Code.DISCREPANCY_OPEN);
    }

    @ParameterizedTest
    @CsvSource({
        "DONE,,true",
        "DONE_WITH_ISSUES,,true",
        "FAILED,,false",
        "CANCELLED,,false",
        "DONE,NOT_REQUIRED,false",
        "DONE,NOT_COLLECTED,true",
        "DONE,COLLECTED_BY_DRIVER,true",
        "DONE,RECEIVED_BY_OFFICE,false",
        "DONE,RETURNED_TO_CUSTOMER,false"
    })
    void BR20_paperworkCountsAsMissingUntilTheOfficeHasIt(String order, @Nullable String paperwork, boolean missing) {
        var readiness = assess(s -> s.status(order, order).paper(paperwork));
        if (missing) {
            assertOnly(readiness, Code.PAPERWORK_MISSING);
        } else {
            assertThat(readiness.findings()).isEmpty();
        }
    }

    @ParameterizedTest
    @CsvSource({
        "DONE,false",
        "DONE_WITH_ISSUES,false",
        "FAILED,false",
        "CANCELLED,false",
        "PLANNED,true",
        "IN_TRANSIT,true",
        ",false"
    })
    void DR03_orderThatIsUnderWayAgainIsReported(@Nullable String current, boolean reported) {
        var readiness = assess(s -> s.status("DONE", current));
        if (reported) {
            assertOnly(readiness, Code.ORDER_NOT_FINAL);
        } else {
            assertThat(readiness.findings()).isEmpty();
        }
    }

    @Test
    void BR24_everyKindOfWarningNeedsItsOwnAcknowledgement() {
        var readiness = PeriodReadiness.assess(
                END, END, 0, List.of(Spec.CLEAN.paper("NOT_COLLECTED").line(1)));

        assertRefused(
                readiness, List.of(), ErrorCode.WARNINGS_NOT_ACKNOWLEDGED, "PERIOD_NOT_ENDED", "PAPERWORK_MISSING");
        // cảnh báo mới xuất hiện sau khi Kế toán xem báo cáo
        assertRefused(readiness, List.of("PERIOD_NOT_ENDED"), ErrorCode.WARNINGS_NOT_ACKNOWLEDGED, "PAPERWORK_MISSING");
        assertThat(readiness.assertCanClose(List.of("PAPERWORK_MISSING", "PERIOD_NOT_ENDED", "KHONG_CON_NUA")))
                .containsExactly(
                        new PeriodReadiness.Acknowledged(Code.PERIOD_NOT_ENDED, 1),
                        new PeriodReadiness.Acknowledged(Code.PAPERWORK_MISSING, 1));
    }

    @Test
    void examplesAreLimitedButTheCountIsNot() {
        var lines = IntStream.range(0, 25)
                .mapToObj(n -> Spec.CLEAN.paper("NOT_COLLECTED").line(n))
                .toList();
        assertThat(PeriodReadiness.assess(END, AFTER, 0, lines).findings())
                .singleElement()
                .satisfies(f -> {
                    assertThat(f.count()).isEqualTo(25);
                    assertThat(f.orders()).hasSize(20);
                });
    }

    private static void assertRefused(
            PeriodReadiness readiness, List<String> acknowledged, ErrorCode code, String... findings) {
        assertThatThrownBy(() -> readiness.assertCanClose(acknowledged))
                .isInstanceOfSatisfying(BusinessRuleViolation.class, e -> {
                    assertThat(e.code()).isEqualTo(code);
                    assertThat(e.details()).extracting(FieldViolation::code).containsExactly(findings);
                });
    }
}
