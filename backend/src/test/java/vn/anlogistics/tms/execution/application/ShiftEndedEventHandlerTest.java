package vn.anlogistics.tms.execution.application;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.execution.domain.DriverEventBatchEngine;
import vn.anlogistics.tms.execution.infrastructure.ShiftStore;

/** TC-115-U1: giờ kết thúc ca là lúc tài xế bấm, không phải lúc có sóng (BR-27, Đ-73). */
class ShiftEndedEventHandlerTest {

    private static final Instant STARTED = Instant.parse("2026-12-26T01:00:00Z");
    private static final Instant LAST = Instant.parse("2026-12-26T12:30:00Z");
    private static final Instant SYNCED = Instant.parse("2026-12-26T16:00:00Z");

    private final ShiftStore shifts = mock(ShiftStore.class);
    private final UUID company = UUID.randomUUID();
    private final UUID driver = UUID.randomUUID();
    private final UUID shift = UUID.randomUUID();

    @Test
    void BR27_endPressedOfflineAt20hCountsAt20h() {
        Instant pressed = Instant.parse("2026-12-26T13:00:00Z");
        end(pressed);
        verify(shifts).closeShift(shift, pressed, SYNCED, "DRIVER", driver);
    }

    @Test
    void BR27_phoneClockAheadGivesTheServerTime() {
        end(SYNCED.plusSeconds(3600));
        verify(shifts).closeShift(shift, SYNCED, SYNCED, "DRIVER", driver);
    }

    @Test
    void BR27_phoneClockBehindDoesNotEndBeforeTheLastActivity() {
        end(STARTED.minusSeconds(3600));
        verify(shifts).closeShift(shift, LAST, SYNCED, "DRIVER", driver);
    }

    private void end(Instant deviceTime) {
        var event = new DriverEventBatchEngine.IncomingEvent(
                UUID.randomUUID(), "SHIFT_ENDED", null, null, null, deviceTime, null, "1.0.0", Map.of());
        var open = new ShiftStore.ShiftRow(shift, company, driver, STARTED, LAST, null, null);
        new ShiftEndedEventHandler(shifts, mock(ActiveTripChecker.class))
                .handle(new DriverEventContext(
                        company, driver, UUID.randomUUID(), SYNCED, Optional.of(open), true, event, null));
    }
}
