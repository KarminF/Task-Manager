package com.taskflow.handler.builtin;

import com.fasterxml.jackson.databind.JsonNode;
import com.taskflow.handler.*;
import org.slf4j.*;
import org.springframework.stereotype.Component;

@Component
public class LogHandler implements JobHandler {
    private static final Logger log = LoggerFactory.getLogger(LogHandler.class);
    @Override public String getName() { return "log"; }
    @Override public void validate(JsonNode p) {
        if (p == null || !p.path("message").isTextual() || p.path("message").asText().isBlank()
                || p.path("message").asText().length() > 4000) {
            throw new IllegalArgumentException("log.message must be a nonblank string of at most 4000 characters");
        }
    }
    @Override public JobResult execute(JobContext context) {
        validate(context.parameters());
        String message = context.parameters().path("message").asText().replaceAll("[\\r\\n]", " ");
        log.info("Log job executionId={} message={}", context.executionId(), message);
        return new JobResult("Message logged");
    }
}
