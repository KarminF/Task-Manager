package com.taskflow.handler;

import com.fasterxml.jackson.databind.JsonNode;
import com.taskflow.execution.TriggerType;
import java.time.Instant;
import java.util.UUID;

public record JobContext(UUID executionId, UUID jobId, TriggerType triggerType,
                         Instant scheduledAt, JsonNode parameters) {}
