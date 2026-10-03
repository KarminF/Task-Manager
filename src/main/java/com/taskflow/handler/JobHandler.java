package com.taskflow.handler;

import com.fasterxml.jackson.databind.JsonNode;

public interface JobHandler {
    String getName();
    void validate(JsonNode parameters);
    JobResult execute(JobContext context) throws Exception;
}
