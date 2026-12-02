package com.taskflow.scheduling;

import com.taskflow.config.RetentionProperties;
import com.taskflow.execution.ExecutionStore;
import org.junit.jupiter.api.Test;
import java.time.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class HistoryRetentionTest {
    private final Clock clock = Clock.fixed(Instant.parse("2026-01-31T00:00:00Z"), ZoneOffset.UTC);
    private final ExecutionStore store = mock(ExecutionStore.class);
    private final StartupRecovery recovery = mock(StartupRecovery.class);

    private HistoryRetention retention(int days, int batchSize) {
        return new HistoryRetention(store, new RetentionProperties(days, 60_000, batchSize), recovery, clock);
    }
    @Test void zeroDaysKeepsHistoryForever() {
        assertThat(retention(0, 100).purge()).isZero();
        verifyNoInteractions(store);
    }
    @Test void deletesInBatchesUntilBacklogIsEmpty() {
        Instant cutoff = Instant.parse("2026-01-01T00:00:00Z");
        when(store.purgeFinishedBefore(cutoff, 2)).thenReturn(2, 2, 1);
        assertThat(retention(30, 2).purge()).isEqualTo(5);
        verify(store, times(3)).purgeFinishedBefore(cutoff, 2);
    }
    @Test void waitsForStartupRecoveryAndSurvivesFailures() {
        var retention = retention(30, 2);
        retention.cleanup();
        verifyNoInteractions(store);
        when(recovery.isReady()).thenReturn(true);
        when(store.purgeFinishedBefore(any(), anyInt())).thenThrow(new IllegalStateException("database down"));
        assertThatCode(retention::cleanup).doesNotThrowAnyException();
    }
}
