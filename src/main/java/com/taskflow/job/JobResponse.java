package com.taskflow.job;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.UUID;

public record JobResponse(UUID id, String name, String handlerName, String cronExpression,
        String timezone, JsonNode parameters, boolean enabled, Instant nextRunAt,
        Instant createdAt, Instant updatedAt) {
    public static JobResponse from(Job job) {
        return new JobResponse(job.getId(), job.getName(), job.getHandlerName(),
                job.getCronExpression(), job.getTimezone(), job.getParameters(),
                job.isEnabled(), job.getNextRunAt(), job.getCreatedAt(), job.getUpdatedAt());
    }
}
