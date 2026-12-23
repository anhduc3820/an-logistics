package vn.anlogistics.tms.execution.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.execution.infrastructure.DriverEventStore;
import vn.anlogistics.tms.execution.infrastructure.UndeliveredEventStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FileStorage;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.StorageUnavailableException;
import vn.anlogistics.tms.shared.events.execution.UndeliveredEventResolved;

/** Văn phòng xem và xử lý sự kiện điện thoại không gửi được (EP-004-T04, Đ-62). */
class OfficeUndeliveredEventUseCasesTest {

    private static final UUID COMPANY = UUID.fromString("0193a6d0-0000-7000-8000-000000000001");
    private static final UUID OFFICE = UUID.fromString("0193a6d0-0000-7000-8000-000000000002");
    private static final UUID EVENT = UUID.fromString("0193a6d0-0000-7000-8000-000000000003");
    private static final UUID TRIP = UUID.fromString("0193a6d0-0000-7000-8000-000000000004");
    private static final Instant NOW = Instant.parse("2026-12-23T02:00:00Z");

    private final CompanyContext context = mock(CompanyContext.class);
    private final UndeliveredEventStore store = mock(UndeliveredEventStore.class);
    private final DriverEventStore driverEvents = mock(DriverEventStore.class);
    private final DispatchApi dispatch = mock(DispatchApi.class);
    private final FileStorage storage = mock(FileStorage.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final IdGenerator ids = mock(IdGenerator.class);
    private final GetUndeliveredEventUseCase get = new GetUndeliveredEventUseCase(context, store, dispatch, storage);
    private final ResolveUndeliveredEventUseCase resolve = new ResolveUndeliveredEventUseCase(
            context, store, driverEvents, events, ids, Clock.fixed(NOW, ZoneOffset.UTC));

    @BeforeEach
    void setUp() {
        var actor = mock(Actor.class);
        when(actor.userId()).thenReturn(OFFICE);
        when(context.requireCompanyId()).thenReturn(COMPANY);
        when(context.currentActor()).thenReturn(Optional.of(actor));
        when(ids.newId()).thenAnswer(call -> UUID.randomUUID());
        when(dispatch.tripCrew(COMPANY, TRIP)).thenReturn(Optional.of(new DispatchApi.TripCrew(false, null, OFFICE)));
        when(storage.headObject(any(), anyString())).thenReturn(Optional.empty());
        when(store.resolve(any(), any(), anyLong(), any(), any(), any(), any())).thenReturn(true);
        stored("TASK_COMPLETED", TRIP, "OPEN", Map.of());
    }

    @Test
    void BR18_entryIsOfferedOnlyForAllowedTypesOfAKnownTrip() {
        assertThat(get.handle(EVENT).canEnter()).isTrue();

        for (String type : List.of("SHIFT_ENDED", "TRIP_ACCEPTED", "INCIDENT_REPORTED", "SOS_RAISED", "LA")) {
            stored(type, TRIP, "OPEN", Map.of());
            assertThat(get.handle(EVENT).canEnter()).as(type).isFalse();
        }
        stored(null, TRIP, "OPEN", Map.of());
        assertThat(get.handle(EVENT).canEnter()).isFalse();
        stored("TASK_COMPLETED", null, "OPEN", Map.of());
        assertThat(get.handle(EVENT).canEnter()).isFalse();
        stored("TASK_COMPLETED", UUID.randomUUID(), "OPEN", Map.of());
        assertThat(get.handle(EVENT).canEnter()).isFalse();
        stored("TASK_COMPLETED", TRIP, "ENTERED", Map.of());
        assertThat(get.handle(EVENT).canEnter()).isFalse();
    }

    @Test
    void photosOnStorageAreOfferedAndMissingOnesAreNamed() {
        String here = key(COMPANY, "jpg");
        String missing = key(COMPANY, "jpg");
        String signature = key(COMPANY, "png");
        String foreign = key(UUID.randomUUID(), "jpg");
        for (String key : List.of(here, signature, foreign)) {
            when(storage.headObject(FileStorage.Bucket.PROOFS, key))
                    .thenReturn(Optional.of(new FileStorage.ObjectMetadata(100, null, null)));
        }
        stored(
                "TASK_COMPLETED",
                TRIP,
                "OPEN",
                Map.of(
                        "photoKeys", List.of(here, missing, 7),
                        "signatureKey", signature,
                        "documentPhotoKeys", List.of(here, foreign)));

        assertThat(get.handle(EVENT).photos())
                .extracting(p -> p.key(), p -> p.uploaded(), p -> p.usableAsDocument())
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(here, true, true),
                        org.assertj.core.groups.Tuple.tuple(missing, false, false),
                        org.assertj.core.groups.Tuple.tuple(signature, true, false),
                        org.assertj.core.groups.Tuple.tuple(foreign, false, false));
        verify(storage, never()).headObject(FileStorage.Bucket.PROOFS, foreign);
    }

    /** Kho ảnh hỏng không được chặn việc xem và bỏ qua thao tác (EP-004-R03). */
    @Test
    void storageFailureLeavesThePhotosUncheckedAndAsksOnlyOnce() {
        String first = key(COMPANY, "jpg");
        String second = key(COMPANY, "jpg");
        String foreign = key(UUID.randomUUID(), "jpg");
        when(storage.headObject(any(), anyString()))
                .thenThrow(new StorageUnavailableException(new IllegalStateException("down")));
        stored("TASK_COMPLETED", TRIP, "OPEN", Map.of("photoKeys", List.of(first, second, foreign)));

        var view = get.handle(EVENT);

        assertThat(view.canEnter()).isTrue();
        assertThat(view.photos())
                .extracting(p -> p.key(), p -> p.checked(), p -> p.uploaded(), p -> p.usableAsDocument())
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(first, false, false, false),
                        org.assertj.core.groups.Tuple.tuple(second, false, false, false),
                        org.assertj.core.groups.Tuple.tuple(foreign, true, false, false));
        verify(storage, times(1)).headObject(any(), anyString());
    }

    @Test
    void anotherCompanysEventIsNotFound() {
        when(store.findById(COMPANY, EVENT)).thenReturn(Optional.empty());

        assertCode(() -> get.handle(EVENT), ErrorCode.NOT_FOUND);
        assertCode(() -> resolve.handle(command("DISMISSED", "x", 0)), ErrorCode.NOT_FOUND);
        verifyNoInteractions(events);
    }

    @Test
    void dismissTellsTheOtherModulesAndTheAuditLog() {
        resolve.handle(command("DISMISSED", "  Bấm nhầm ", 0));

        verify(store).resolve(COMPANY, EVENT, 0, "DISMISSED", "Bấm nhầm", OFFICE, NOW);
        var published = ArgumentCaptor.forClass(Object.class);
        verify(events, org.mockito.Mockito.times(2)).publishEvent(published.capture());
        assertThat(published.getAllValues()).anySatisfy(e -> {
            assertThat(e).isInstanceOf(UndeliveredEventResolved.class);
            var resolved = (UndeliveredEventResolved) e;
            assertThat(resolved.undeliveredEventId()).isEqualTo(EVENT);
            assertThat(resolved.resolution()).isEqualTo("DISMISSED");
            assertThat(resolved.note()).isEqualTo("Bấm nhầm");
            assertThat(resolved.officeUserId()).isEqualTo(OFFICE);
        });
        assertThat(published.getAllValues()).anySatisfy(e -> assertThat(e).isInstanceOf(AuditRecord.class));
    }

    @Test
    void dismissNeedsANote() {
        assertCode(() -> resolve.handle(command("DISMISSED", null, 0)), ErrorCode.VALIDATION_FAILED);
        assertCode(() -> resolve.handle(command("DISMISSED", " ", 0)), ErrorCode.VALIDATION_FAILED);
        verifyNoInteractions(events);
    }

    @Test
    void enteredNeedsTheEventInTheDriverEvents() {
        assertCode(() -> resolve.handle(command("ENTERED", null, 0)), ErrorCode.INVALID_STATE_TRANSITION);
        verifyNoInteractions(events);

        when(driverEvents.existsById(EVENT)).thenReturn(true);
        resolve.handle(command("ENTERED", null, 0));
        verify(store).resolve(COMPANY, EVENT, 0, "ENTERED", null, OFFICE, NOW);
    }

    @Test
    void staleVersionAndSecondResolutionAreRefused() {
        assertCode(() -> resolve.handle(command("DISMISSED", "x", 3)), ErrorCode.VERSION_CONFLICT);

        stored("TASK_COMPLETED", TRIP, "DISMISSED", Map.of());
        assertCode(() -> resolve.handle(command("DISMISSED", "x", 0)), ErrorCode.INVALID_STATE_TRANSITION);

        stored("TASK_COMPLETED", TRIP, "OPEN", Map.of());
        when(store.resolve(any(), any(), anyLong(), any(), any(), any(), any())).thenReturn(false);
        assertCode(() -> resolve.handle(command("DISMISSED", "x", 0)), ErrorCode.VERSION_CONFLICT);
        verifyNoInteractions(events);
    }

    private static ResolveUndeliveredEventUseCase.Command command(
            String resolution, @Nullable String note, long version) {
        return new ResolveUndeliveredEventUseCase.Command(
                EVENT, ResolveUndeliveredEventUseCase.Resolution.valueOf(resolution), note, version);
    }

    private void stored(@Nullable String type, @Nullable UUID tripId, String resolution, Map<String, Object> payload) {
        when(store.findById(COMPANY, EVENT))
                .thenReturn(Optional.of(new UndeliveredEventStore.Row(
                        EVENT, type, tripId, null, null, payload, NOW, "INTERNAL_ERROR", NOW, resolution, null, 0)));
    }

    private static String key(UUID company, String extension) {
        return "proofs/" + company + "/2026/12/" + UUID.randomUUID() + "." + extension;
    }

    private static void assertCode(ThrowingCallable call, ErrorCode code) {
        assertThatThrownBy(call)
                .isInstanceOfSatisfying(
                        BusinessRuleViolation.class, e -> assertThat(e.code()).isEqualTo(code));
    }
}
