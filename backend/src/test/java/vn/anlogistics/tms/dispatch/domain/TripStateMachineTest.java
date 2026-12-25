package vn.anlogistics.tms.dispatch.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static vn.anlogistics.tms.dispatch.domain.TripStatus.ACCEPTED;
import static vn.anlogistics.tms.dispatch.domain.TripStatus.CANCELLED;
import static vn.anlogistics.tms.dispatch.domain.TripStatus.COMPLETED;
import static vn.anlogistics.tms.dispatch.domain.TripStatus.DISPATCHED;
import static vn.anlogistics.tms.dispatch.domain.TripStatus.DRAFT;
import static vn.anlogistics.tms.dispatch.domain.TripStatus.IN_PROGRESS;
import static vn.anlogistics.tms.dispatch.domain.TripStatus.TRANSFERRED;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;

/** Máy trạng thái chuyến đúng sơ đồ tab 2 § Chuyến. */
class TripStateMachineTest {

    private record Arrow(TripStatus from, TripStatus to) {}

    /** Chép thẳng từ sơ đồ tab 2, không dựa vào cài đặt. */
    private static Set<Arrow> diagram(TripKind kind) {
        var arrows = new HashSet<>(List.of(
                new Arrow(IN_PROGRESS, COMPLETED),
                new Arrow(IN_PROGRESS, TRANSFERRED),
                new Arrow(TRANSFERRED, COMPLETED),
                new Arrow(DRAFT, CANCELLED),
                new Arrow(IN_PROGRESS, CANCELLED)));
        if (kind == TripKind.OWN) {
            arrows.add(new Arrow(DRAFT, DISPATCHED));
            arrows.add(new Arrow(DISPATCHED, DRAFT));
            arrows.add(new Arrow(DISPATCHED, ACCEPTED));
            arrows.add(new Arrow(ACCEPTED, IN_PROGRESS));
            arrows.add(new Arrow(DISPATCHED, IN_PROGRESS));
            arrows.add(new Arrow(DISPATCHED, CANCELLED));
            arrows.add(new Arrow(ACCEPTED, CANCELLED));
        } else {
            arrows.add(new Arrow(DRAFT, IN_PROGRESS));
        }
        return arrows;
    }

    private static final List<TripTransition> ALL = List.of(
            new TripTransition.Dispatch(),
            new TripTransition.Recall(),
            new TripTransition.Accept(),
            new TripTransition.Reject(),
            new TripTransition.Start(),
            new TripTransition.StartWithoutAccept(),
            new TripTransition.Transfer(),
            new TripTransition.Complete(),
            new TripTransition.Cancel());

    @Test
    void ownTripFollowsDispatchAcceptStartComplete() {
        var status = Trip.apply(DRAFT, TripKind.OWN, new TripTransition.Dispatch());
        status = Trip.apply(status, TripKind.OWN, new TripTransition.Accept());
        status = Trip.apply(status, TripKind.OWN, new TripTransition.Start());
        assertThat(Trip.apply(status, TripKind.OWN, new TripTransition.Complete()))
                .isEqualTo(COMPLETED);
    }

    @Test
    void BR29_rejectAndRecallReturnDispatchedTripToDraft() {
        assertThat(Trip.apply(DISPATCHED, TripKind.OWN, new TripTransition.Reject()))
                .isEqualTo(DRAFT);
        assertThat(Trip.apply(DISPATCHED, TripKind.OWN, new TripTransition.Recall()))
                .isEqualTo(DRAFT);
    }

    /** Đ-42: chuyến thuê ngoài xuất phát bằng nút "Gửi", đi thẳng sang đang chạy. */
    @Test
    void outsourcedDispatchStartsTheTripDirectly() {
        assertThat(Trip.apply(DRAFT, TripKind.OUTSOURCED, new TripTransition.Dispatch()))
                .isEqualTo(IN_PROGRESS);
        assertRejected(IN_PROGRESS, TripKind.OUTSOURCED, new TripTransition.Dispatch());
        assertRejected(DRAFT, TripKind.OUTSOURCED, new TripTransition.Accept());
        assertRejected(DRAFT, TripKind.OUTSOURCED, new TripTransition.Recall());
        assertRejected(DRAFT, TripKind.OUTSOURCED, new TripTransition.Reject());
    }

    @Test
    void transferredTripCannotBeCancelled() {
        assertRejected(TRANSFERRED, TripKind.OWN, new TripTransition.Cancel());
    }

    @Test
    void ownTripCannotStartFromDraft() {
        assertRejected(DRAFT, TripKind.OWN, new TripTransition.Start());
    }

    /** TC-113-U1: chạy khi chưa nhận là một mũi tên riêng, chỉ từ "Đã gửi" của chuyến xe công ty. */
    @Test
    void startWithoutAcceptIsOnlyPossibleForADispatchedOwnTrip() {
        assertThat(Trip.apply(DISPATCHED, TripKind.OWN, new TripTransition.StartWithoutAccept()))
                .isEqualTo(IN_PROGRESS);
        for (var from : List.of(DRAFT, ACCEPTED, IN_PROGRESS, TRANSFERRED, COMPLETED, CANCELLED)) {
            assertRejected(from, TripKind.OWN, new TripTransition.StartWithoutAccept());
        }
        assertRejected(DISPATCHED, TripKind.OWN, new TripTransition.Start());
        assertRejected(DRAFT, TripKind.OUTSOURCED, new TripTransition.StartWithoutAccept());
    }

    @Test
    void acceptedTripCannotBeRecalled() {
        assertRejected(ACCEPTED, TripKind.OWN, new TripTransition.Recall());
    }

    @Test
    void everyStatusKindTransitionMatchesTheDiagram() {
        for (var kind : TripKind.values()) {
            for (var from : TripStatus.values()) {
                var reachable = ALL.stream()
                        .flatMap(t -> {
                            try {
                                return Arrays.stream(new Arrow[] {new Arrow(from, Trip.apply(from, kind, t))});
                            } catch (BusinessRuleViolation e) {
                                return Arrays.stream(new Arrow[0]);
                            }
                        })
                        .collect(java.util.stream.Collectors.toSet());
                var expected = diagram(kind).stream()
                        .filter(a -> a.from() == from)
                        .collect(java.util.stream.Collectors.toSet());

                assertThat(reachable).as("%s %s", kind, from).isEqualTo(expected);
            }
        }
    }

    @Provide
    Arbitrary<List<TripTransition>> sequences() {
        return Arbitraries.of(ALL).list().ofMaxSize(30);
    }

    @Property
    void randomSequencesOnlyWalkTheDiagram(@ForAll("sequences") List<TripTransition> sequence, @ForAll TripKind kind) {
        TripStatus status = DRAFT;
        for (var transition : sequence) {
            try {
                var next = Trip.apply(status, kind, transition);
                assertThat(diagram(kind)).contains(new Arrow(status, next));
                status = next;
            } catch (BusinessRuleViolation e) {
                assertThat(e.code()).isEqualTo(ErrorCode.INVALID_STATE_TRANSITION);
            }
        }
    }

    private static void assertRejected(TripStatus from, TripKind kind, TripTransition transition) {
        assertThatThrownBy(() -> Trip.apply(from, kind, transition))
                .isInstanceOfSatisfying(
                        BusinessRuleViolation.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID_STATE_TRANSITION));
    }

    @Test
    void BR26_oldTripTransferredThenCompleted() {
        var transferred = Trip.apply(IN_PROGRESS, TripKind.OWN, new TripTransition.Transfer());
        assertThat(transferred).isEqualTo(TRANSFERRED);
        assertThat(Trip.apply(transferred, TripKind.OWN, new TripTransition.Complete()))
                .isEqualTo(COMPLETED);
    }

    @Test
    void BR26_transferredTripCannotBeCancelled() {
        assertThatThrownBy(() -> Trip.apply(TRANSFERRED, TripKind.OWN, new TripTransition.Cancel()))
                .isInstanceOfSatisfying(
                        BusinessRuleViolation.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID_STATE_TRANSITION));
    }

    @Test
    void BR26_cannotTransferTripThatIsNotRunning() {
        for (var status : List.of(DRAFT, DISPATCHED, ACCEPTED, TRANSFERRED, COMPLETED, CANCELLED)) {
            assertThatThrownBy(() -> Trip.apply(status, TripKind.OWN, new TripTransition.Transfer()))
                    .isInstanceOf(BusinessRuleViolation.class);
        }
    }
}
