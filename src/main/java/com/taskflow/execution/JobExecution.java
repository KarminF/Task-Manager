package com.taskflow.execution;

import com.fasterxml.jackson.databind.JsonNode;
import com.taskflow.job.Job;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "job_executions")
public class JobExecution {
    @Id private UUID id;
    private UUID jobId;
    private String handlerName;
    @JdbcTypeCode(SqlTypes.JSON) private JsonNode parameters;
    @Enumerated(EnumType.STRING) private TriggerType triggerType;
    private Instant scheduledAt;
    private Instant startedAt;
    private Instant finishedAt;
    @Enumerated(EnumType.STRING) private ExecutionStatus status;
    @Column(columnDefinition = "text") private String result;
    @Column(length = 2000) private String errorMessage;
    private Long durationMs;
    private Instant createdAt;

    protected JobExecution() {}
    public JobExecution(Job job, TriggerType type, Instant scheduledAt, Instant now) {
        id = UUID.randomUUID();
        jobId = job.getId();
        handlerName = job.getHandlerName();
        parameters = job.getParameters();
        triggerType = type;
        this.scheduledAt = scheduledAt;
        createdAt = now;
        status = ExecutionStatus.PENDING;
    }
    public void complete(String result, String error, Instant now) {
        if (status != ExecutionStatus.RUNNING) {
            throw new IllegalStateException("Only RUNNING executions may complete");
        }
        finishedAt = now;
        durationMs = Math.max(0, Duration.between(startedAt, now).toMillis());
        this.result = result;
        errorMessage = error == null ? null : error.substring(0, Math.min(error.length(), 2000));
        status = error == null ? ExecutionStatus.SUCCESS : ExecutionStatus.FAILED;
    }
    public UUID getId() { return id; }
    public UUID getJobId() { return jobId; }
    public String getHandlerName() { return handlerName; }
    public JsonNode getParameters() { return parameters.deepCopy(); }
    public TriggerType getTriggerType() { return triggerType; }
    public Instant getScheduledAt() { return scheduledAt; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getFinishedAt() { return finishedAt; }
    public ExecutionStatus getStatus() { return status; }
    public String getResult() { return result; }
    public String getErrorMessage() { return errorMessage; }
    public Long getDurationMs() { return durationMs; }
    public Instant getCreatedAt() { return createdAt; }
}
