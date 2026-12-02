package com.taskflow.config;

import jakarta.validation.constraints.*;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Age-based cleanup of finished executions. {@code days = 0} keeps history forever. */
@Validated
@ConfigurationProperties("taskflow.retention")
public record RetentionProperties(@Min(0) int days, @Min(1000) long cleanupIntervalMs, @Min(1) int batchSize) {
    public boolean enabled() { return days > 0; }
}
