package com.taskflow.config;

import jakarta.validation.constraints.*;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("taskflow.executor")
public record ExecutorProperties(@Min(1) int coreSize, @Min(1) int maxSize, @Min(1) int queueCapacity) {
    public ExecutorProperties {
        if (maxSize < coreSize) throw new IllegalArgumentException("executor.max-size must be >= core-size");
    }
}
