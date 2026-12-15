package vn.anlogistics.tms.execution.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.execution.infrastructure.ProofStore;
import vn.anlogistics.tms.execution.infrastructure.ProofStore.PurgeCandidate;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.FileStorage;

class ProofObjectRetentionJobTest {

    private static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");

    private final UUID company = UUID.randomUUID();
    private final ProofStore proofs = mock(ProofStore.class);
    private final DispatchApi dispatch = mock(DispatchApi.class);
    private final FileStorage storage = mock(FileStorage.class);
    private final SettingsApi settings = mock(SettingsApi.class);
    private final ProofObjectRetentionJob job = new ProofObjectRetentionJob(
            mock(JdbcClient.class),
            settings,
            proofs,
            dispatch,
            storage,
            Clock.fixed(NOW, ZoneOffset.UTC),
            new SimpleMeterRegistry());

    private PurgeCandidate candidate(String capturedAt, UUID task) {
        return new PurgeCandidate(
                UUID.randomUUID(), task, "proofs/x/" + capturedAt + ".jpg", Instant.parse(capturedAt));
    }

    private void given(List<PurgeCandidate> batch, Map<UUID, Short> overrides) {
        when(settings.get(company, SettingKey.RETENTION_PHOTO_MONTHS)).thenReturn(24);
        when(proofs.findUnpurgedCapturedBefore(eq(company), any(), any(), any(), anyInt()))
                .thenReturn(batch);
        when(dispatch.photoRetentionOverrides(eq(company), any())).thenReturn(overrides);
        when(dispatch.stopTasksPastShortRetention(eq(company), anyInt(), any(), anyInt()))
                .thenReturn(Map.of());
        when(proofs.findUnpurgedByTasks(eq(company), any())).thenReturn(List.of());
    }

    @Test
    void RET_deletesObjectPastDefaultRetentionAndRecordsPurge() {
        var old = candidate("2024-06-01T00:00:00Z", UUID.randomUUID());
        given(List.of(old), Map.of());

        assertThat(job.cleanupCompany(company)).isEqualTo(1);

        verify(storage).deleteObject(FileStorage.Bucket.PROOFS, old.s3Key());
        verify(proofs).markPurged(company, old.id(), NOW);
    }

    @Test
    void RET_keepsObjectOfCustomerWithLongerRetention() {
        var task = UUID.randomUUID();
        var old = candidate("2024-06-01T00:00:00Z", task);
        given(List.of(old), Map.of(task, (short) 36));

        assertThat(job.cleanupCompany(company)).isZero();

        verify(storage, never()).deleteObject(any(), any());
        verify(proofs, never()).markPurged(any(), any(), any());
    }

    @Test
    void RET_deletesObjectOfCustomerWithShorterRetention() {
        var task = UUID.randomUUID();
        var recent = candidate("2026-01-01T00:00:00Z", task);
        given(List.of(), Map.of());
        when(dispatch.stopTasksPastShortRetention(eq(company), anyInt(), any(), anyInt()))
                .thenReturn(Map.of(task, (short) 6));
        when(proofs.findUnpurgedByTasks(eq(company), any())).thenReturn(List.of(recent));

        assertThat(job.cleanupCompany(company)).isEqualTo(1);

        verify(storage).deleteObject(FileStorage.Bucket.PROOFS, recent.s3Key());
    }

    @Test
    void RET_storageFailureIsRetriedNextNightWithoutRecordingPurge() {
        var old = candidate("2024-06-01T00:00:00Z", UUID.randomUUID());
        given(List.of(old), Map.of());
        doThrow(new IllegalStateException("S3 down")).when(storage).deleteObject(any(), any());

        assertThat(job.cleanupCompany(company)).isZero();

        verify(proofs, never()).markPurged(any(), any(), any());
    }
}
