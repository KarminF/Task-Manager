package com.taskflow.execution;

import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

class JobStatsResponseTest {
    @Test void summarizesCountsRateAndAverage() {
        UUID job = UUID.randomUUID();
        var stats = JobStatsResponse.of(job, Map.of(ExecutionStatus.SUCCESS, 2L, ExecutionStatus.FAILED, 1L,
                ExecutionStatus.PENDING, 1L), 12.345, Instant.EPOCH, Instant.EPOCH.plusSeconds(1));
        assertThat(stats.total()).isEqualTo(4);
        assertThat(stats.pending()).isEqualTo(1);
        assertThat(stats.running()).isZero();
        assertThat(stats.successRatePercent()).isEqualTo(66.67);
        assertThat(stats.averageDurationMs()).isEqualTo(12.3);
        assertThat(stats.lastFailureAt()).isEqualTo(Instant.EPOCH.plusSeconds(1));
    }
    @Test void leavesRateEmptyUntilARunFinishes() {
        var stats = JobStatsResponse.of(UUID.randomUUID(), Map.of(ExecutionStatus.RUNNING, 1L), null, null, null);
        assertThat(stats.total()).isEqualTo(1);
        assertThat(stats.successRatePercent()).isNull();
        assertThat(stats.averageDurationMs()).isNull();
    }
}
