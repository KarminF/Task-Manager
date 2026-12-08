package com.taskflow.handler;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;

public interface JobHandler {
    String getName();
    /** Short human-readable summary shown to API clients. */
    default String getDescription() { return ""; }
    /** Parameters accepted by {@link #validate(JsonNode)}; empty when the handler documents none. */
    default List<ParameterSpec> getParameters() { return List.of(); }
    void validate(JsonNode parameters);
    JobResult execute(JobContext context) throws Exception;
}
