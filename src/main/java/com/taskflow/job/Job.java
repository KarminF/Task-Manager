package com.taskflow.job;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "jobs")
public class Job {
    @Id private UUID id;
    private String name;
    private String handlerName;
    private String cronExpression;
    private String timezone;
    @JdbcTypeCode(SqlTypes.JSON) private JsonNode parameters;
    private boolean enabled;
    private Instant nextRunAt;
    private Instant createdAt;
    private Instant updatedAt;
    @Version private long version;

    protected Job() {}
    public Job(JobRequest request, Instant nextRunAt, Instant now) {
        id = UUID.randomUUID();
        createdAt = now;
        update(request, nextRunAt, now);
    }
    public void update(JobRequest request, Instant next, Instant now) {
        name = request.name();
        handlerName = request.handlerName();
        cronExpression = request.cronExpression();
        timezone = request.timezone();
        parameters = request.parameters().deepCopy();
        enabled = request.enabled();
        nextRunAt = next;
        updatedAt = now;
    }
    public void setEnabled(boolean value, Instant next, Instant now) {
        enabled = value;
        nextRunAt = next;
        updatedAt = now;
    }
    public void advance(Instant next, Instant now) { nextRunAt = next; updatedAt = now; }
    public UUID getId() { return id; }
    public String getName() { return name; }
    public String getHandlerName() { return handlerName; }
    public String getCronExpression() { return cronExpression; }
    public String getTimezone() { return timezone; }
    public JsonNode getParameters() { return parameters.deepCopy(); }
    public boolean isEnabled() { return enabled; }
    public Instant getNextRunAt() { return nextRunAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
