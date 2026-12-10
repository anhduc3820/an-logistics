package vn.anlogistics.tms.tracking.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.tracking.domain.VehiclePositionProvider.ProviderCursor;

class SimulatedPositionProviderTest {

    private static final Instant NOW = Instant.parse("2026-12-10T08:00:00Z");

    private final DeviceStore devices = mock(DeviceStore.class);

    private SimulatedPositionProvider at(Instant now) {
        return new SimulatedPositionProvider(devices, Clock.fixed(now, ZoneOffset.UTC));
    }

    @Test
    void reportsOnePositionPerMappedDeviceAndMovesAlongTheRoute() {
        when(devices.activeDeviceIds()).thenReturn(List.of("SIM-1", "SIM-2"));

        var first = at(NOW).fetch(new ProviderCursor(null));
        var again = at(NOW).fetch(first.next());
        var later = at(NOW.plusSeconds(30)).fetch(first.next());

        assertThat(first.positions())
                .hasSize(2)
                .allSatisfy(p -> assertThat(p.recordedAt()).isEqualTo(NOW));
        assertThat(again.positions()).isEqualTo(first.positions());
        assertThat(later.positions().getFirst().lat())
                .isNotEqualTo(first.positions().getFirst().lat());
        assertThat(first.next().value()).isEqualTo(NOW.toString());
        assertThat(at(NOW).distanceKm("SIM-1", NOW, NOW)).isEmpty();
    }
}
