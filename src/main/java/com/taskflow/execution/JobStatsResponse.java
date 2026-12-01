package com.taskflow.execution;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** Aggregated execution history of one job. Rates and averages are null until a run has finished. */
public record JobStatsResponse(UUID jobId, long total, long pending, long running, long succeeded, long failed,
        Double successRatePercent, Double averageDurationMs, Instant lastSuccessAt, Instant lastFailureAt) {
    public static JobStatsResponse of(UUID jobId, Map<ExecutionStatus, Long> counts, Double averageDurationMs,
                                      Instant lastSuccessAt, Instant lastFailureAt) {
        long pending = counts.getOrDefault(ExecutionStatus.PENDING, 0L);
        long running = counts.getOrDefault(ExecutionStatus.RUNNING, 0L);
        long succeeded = counts.getOrDefault(ExecutionStatus.SUCCESS, 0L);
        long failed = counts.getOrDefault(ExecutionStatus.FAILED, 0L);
        long finished = succeeded + failed;
        Double rate = finished == 0 ? null : Math.round(succeeded * 10_000.0 / finished) / 100.0;
        Double average = averageDurationMs == null ? null : Math.round(averageDurationMs * 10) / 10.0;
        return new JobStatsResponse(jobId, pending + running + finished, pending, running, succeeded, failed,
                rate, average, lastSuccessAt, lastFailureAt);
    }
}
