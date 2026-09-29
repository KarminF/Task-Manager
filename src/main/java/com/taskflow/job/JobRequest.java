package com.taskflow.job;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.*;

public record JobRequest(
        @NotBlank @Size(max = 200) String name,
        @NotBlank @Size(max = 100) String handlerName,
        @NotBlank @Size(max = 200) String cronExpression,
        @NotBlank @Size(max = 100) String timezone,
        @NotNull JsonNode parameters,
        @NotNull Boolean enabled) {}
