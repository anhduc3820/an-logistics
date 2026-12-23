package vn.anlogistics.tms.execution.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.execution.domain.DriverEventBatchEngine.IncomingEvent;
import vn.anlogistics.tms.execution.infrastructure.ShiftStore;
import vn.anlogistics.tms.shared.events.execution.PhoneLocationsRecorded;

class LocationSamplesEventHandlerTest {

    /** Gửi lại cùng sự kiện thì tracking nhận ra nhờ cùng mã, không ghi điểm hai lần (ENG-010). */
    @Test
    void publishedEventCarriesTheIdOfTheDriverEvent() {
        var publisher = mock(ApplicationEventPublisher.class);
        var dispatch = mock(DispatchApi.class);
        when(dispatch.activeVehicleOf(any(), any())).thenReturn(Optional.empty());
        var handler = new LocationSamplesEventHandler(publisher, mock(ShiftStore.class), dispatch);
        var now = Instant.parse("2026-12-22T02:00:00Z");
        var event = new IncomingEvent(
                UUID.randomUUID(),
                "LOCATION_SAMPLES",
                null,
                null,
                null,
                now,
                null,
                "1.0.0",
                Map.of("points", List.of(Map.of("recordedAt", now.toString(), "lat", 10.5, "lon", 106.5))));
        var shift = mock(ShiftStore.ShiftRow.class);
        when(shift.id()).thenReturn(UUID.randomUUID());
        var context = new DriverEventContext(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), now, Optional.of(shift), true, event, null);

        handler.handle(context);
        handler.handle(context);

        var published = ArgumentCaptor.forClass(PhoneLocationsRecorded.class);
        verify(publisher, times(2)).publishEvent(published.capture());
        assertThat(published.getAllValues())
                .extracting(PhoneLocationsRecorded::eventId)
                .containsOnly(event.eventId());
    }
}
