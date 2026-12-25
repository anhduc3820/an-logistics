package vn.anlogistics.tms.shared.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** TC-506-U1: tên hiển thị và điều kiện phát lại của một sự kiện hết lượt (ENG-506). */
class FailedEventUseCasesTest {

    private static final String LISTENER = FailedEventUseCasesTest.class.getName() + ".on(java.lang.String)";

    private static FailedEventStore.Row row(String listenerId, String eventType) {
        return new FailedEventStore.Row(
                UUID.randomUUID(), listenerId, eventType, "FAILED", 11, Instant.parse("2026-12-25T00:00:00Z"));
    }

    @Test
    void shortensListenerToClassAndMethod() {
        assertThat(ListFailedEventsUseCase.shortListener("a.b.settlement.FactsListener.on(a.b.events.TripCompleted)"))
                .isEqualTo("FactsListener.on");
        assertThat(ListFailedEventsUseCase.shortListener("a.b.FactsListener.on"))
                .isEqualTo("FactsListener.on");
        assertThat(ListFailedEventsUseCase.shortListener("custom-id")).isEqualTo("custom-id");
    }

    @Test
    void replayableOnlyWhenEventAndListenerStillExist() {
        assertThat(ListFailedEventsUseCase.isReplayable(row(LISTENER, "java.lang.String")))
                .isTrue();
        assertThat(ListFailedEventsUseCase.isReplayable(row(LISTENER, "a.b.RemovedEvent")))
                .isFalse();
        assertThat(ListFailedEventsUseCase.isReplayable(
                        row("a.b.RemovedListener.on(java.lang.String)", "java.lang.String")))
                .isFalse();
    }
}
