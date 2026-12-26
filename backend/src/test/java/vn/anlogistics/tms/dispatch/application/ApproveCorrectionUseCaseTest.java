package vn.anlogistics.tms.dispatch.application;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.context.ApplicationEventPublisher;
import vn.anlogistics.tms.dispatch.domain.CorrectionField;
import vn.anlogistics.tms.dispatch.domain.CorrectionStatus;
import vn.anlogistics.tms.dispatch.domain.TripStatus;
import vn.anlogistics.tms.dispatch.infrastructure.CorrectionStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStopStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.dispatch.infrastructure.WorkItemStore;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;

class ApproveCorrectionUseCaseTest {

    private final UUID company = UUID.randomUUID();
    private final UUID tripId = UUID.randomUUID();
    private final UUID correctionId = UUID.randomUUID();

    @Test
    void BR22_approvalRejectedWhenValueChangedSinceRequest() {
        var context = mock(CompanyContext.class, Mockito.RETURNS_DEEP_STUBS);
        var trips = mock(TripStore.class);
        var corrections = mock(CorrectionStore.class);
        var row = mock(CorrectionStore.Row.class);
        var trip = mock(TripStore.TripRow.class);

        when(context.requireCompanyId()).thenReturn(company);
        var actor = mock(Actor.class);
        when(actor.userId()).thenReturn(UUID.randomUUID());
        when(context.currentActor()).thenReturn(Optional.of(actor));
        when(corrections.findByIdForUpdate(company, correctionId)).thenReturn(Optional.of(row));
        when(row.id()).thenReturn(correctionId);
        when(row.tripId()).thenReturn(tripId);
        when(row.status()).thenReturn(CorrectionStatus.PENDING_APPROVAL);
        when(row.createdBy()).thenReturn(UUID.randomUUID());
        when(row.field()).thenReturn(CorrectionField.ODOMETER_END);
        when(row.oldValue()).thenReturn("200");
        when(row.newValue()).thenReturn("260");
        when(trips.findByIdForUpdate(company, tripId)).thenReturn(Optional.of(trip));
        when(trip.id()).thenReturn(tripId);
        when(trip.status()).thenReturn(TripStatus.COMPLETED);
        when(trip.odometerStartKm()).thenReturn(new BigDecimal("100"));
        // sau khi đề nghị, một lần sửa khác đã đổi km cuối
        when(trips.findOdometerEndKm(company, tripId)).thenReturn(new BigDecimal("208"));

        var settings = mock(SettingsApi.class);
        when(settings.get(company, SettingKey.EDIT_APPROVAL_THRESHOLD_PCT)).thenReturn(10);
        when(settings.get(company, SettingKey.BUSINESS_DAY_CUTOFF_TIME)).thenReturn("04:00");

        var useCase = new ApproveCorrectionUseCase(
                context,
                trips,
                corrections,
                mock(WorkItemStore.class),
                new CorrectionEvaluator(trips, mock(TripStopStore.class), corrections, settings),
                mock(CorrectionApplier.class),
                Clock.fixed(Instant.parse("2026-12-10T00:00:00Z"), ZoneOffset.UTC),
                mock(ApplicationEventPublisher.class));

        assertThatThrownBy(() -> useCase.handle(new ApproveCorrectionUseCase.Command(correctionId, 0, null)))
                .isInstanceOfSatisfying(
                        BusinessRuleViolation.class,
                        e -> org.assertj.core.api.Assertions.assertThat(e.code())
                                .isEqualTo(ErrorCode.VERSION_CONFLICT));
        org.assertj.core.api.Assertions.assertThat(
                        Mockito.mockingDetails(corrections).getInvocations())
                .noneMatch(i -> i.getMethod().getName().equals("decide"));
    }
}
