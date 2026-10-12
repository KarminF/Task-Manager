package com.taskflow.execution;

import java.time.Instant;
import java.util.UUID;

public record ExecutionResponse(UUID id, UUID jobId, TriggerType triggerType, Instant scheduledAt,
        Instant startedAt, Instant finishedAt, ExecutionStatus status, String result,
        String errorMessage, Long durationMs, Instant createdAt) {
    public static ExecutionResponse from(JobExecution e) {
        return new ExecutionResponse(e.getId(), e.getJobId(), e.getTriggerType(), e.getScheduledAt(),
                e.getStartedAt(), e.getFinishedAt(), e.getStatus(), e.getResult(),
                e.getErrorMessage(), e.getDurationMs(), e.getCreatedAt());
    }
}
