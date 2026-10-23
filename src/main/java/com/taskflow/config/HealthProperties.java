package com.taskflow.config;

import jakarta.validation.constraints.*;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;
import java.net.URI;
import java.util.Map;

@Validated
@ConfigurationProperties("taskflow.health")
public record HealthProperties(@Min(1) int connectTimeoutMs, @Min(1) int requestTimeoutMs,
                               @NotEmpty Map<String, URI> targets) {}
