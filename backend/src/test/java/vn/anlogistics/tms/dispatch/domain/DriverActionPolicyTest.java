package vn.anlogistics.tms.dispatch.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static vn.anlogistics.tms.dispatch.domain.DriverActionPolicy.Action.ACCEPT;
import static vn.anlogistics.tms.dispatch.domain.DriverActionPolicy.Action.ACKNOWLEDGE;
import static vn.anlogistics.tms.dispatch.domain.DriverActionPolicy.Action.REJECT;
import static vn.anlogistics.tms.dispatch.domain.DriverActionPolicy.Action.SEE;
import static vn.anlogistics.tms.dispatch.domain.DriverActionPolicy.Outcome.CONFLICT;
import static vn.anlogistics.tms.dispatch.domain.DriverActionPolicy.Outcome.NOTHING_TO_DO;
import static vn.anlogistics.tms.dispatch.domain.DriverActionPolicy.Outcome.PERFORM;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class DriverActionPolicyTest {

    @Test
    void BR29_currentDriverActsOnDispatchedTrip() {
        assertThat(DriverActionPolicy.decide(SEE, TripStatus.DISPATCHED, true)).isEqualTo(PERFORM);
        assertThat(DriverActionPolicy.decide(ACCEPT, TripStatus.DISPATCHED, true))
                .isEqualTo(PERFORM);
        assertThat(DriverActionPolicy.decide(REJECT, TripStatus.DISPATCHED, true))
                .isEqualTo(PERFORM);
    }

    @Test
    void BR16_actionAfterRecallIsConflict() {
        assertThat(DriverActionPolicy.decide(ACCEPT, TripStatus.DRAFT, true)).isEqualTo(CONFLICT);
        assertThat(DriverActionPolicy.decide(SEE, TripStatus.DRAFT, true)).isEqualTo(CONFLICT);
        assertThat(DriverActionPolicy.decide(ACKNOWLEDGE, TripStatus.CANCELLED, true))
                .isEqualTo(CONFLICT);
    }

    @ParameterizedTest
    @EnumSource(DriverActionPolicy.Action.class)
    void BR16_replacedDriverIsAlwaysConflict(DriverActionPolicy.Action action) {
        assertThat(DriverActionPolicy.decide(action, TripStatus.DISPATCHED, false))
                .isEqualTo(CONFLICT);
    }

    @ParameterizedTest
    @EnumSource(
            value = TripStatus.class,
            names = {"ACCEPTED", "IN_PROGRESS", "TRANSFERRED", "COMPLETED"})
    void lateTripSeenIsApplied(TripStatus status) {
        assertThat(DriverActionPolicy.decide(SEE, status, true)).isEqualTo(NOTHING_TO_DO);
        assertThat(DriverActionPolicy.decide(ACKNOWLEDGE, status, true)).isEqualTo(NOTHING_TO_DO);
    }

    @Test
    void BR16_acceptingTwiceIsConflict() {
        assertThat(DriverActionPolicy.decide(ACCEPT, TripStatus.ACCEPTED, true)).isEqualTo(CONFLICT);
    }
}
