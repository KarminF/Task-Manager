package com.taskflow.handler.builtin;

import com.fasterxml.jackson.databind.JsonNode;
import com.taskflow.handler.*;
import org.springframework.stereotype.Component;
import java.util.List;

@Component
public class DelayHandler implements JobHandler {
    @Override public String getName() { return "delay"; }
    @Override public String getDescription() { return "Waits for a fixed time and can fail on purpose; useful for testing."; }
    @Override public List<ParameterSpec> getParameters() {
        return List.of(ParameterSpec.integer("durationMs", "Wait time in milliseconds.", 0, 30_000, 1000),
                ParameterSpec.bool("shouldFail", "Throw an error after waiting.", false));
    }
    @Override public void validate(JsonNode p) {
        if (p == null || !p.path("durationMs").isIntegralNumber()
                || !p.path("durationMs").canConvertToLong() || p.path("durationMs").asLong() < 0
                || p.path("durationMs").asLong() > 30000) {
            throw new IllegalArgumentException("delay.durationMs must be an integer between 0 and 30000");
        }
        if (!p.path("shouldFail").isBoolean()) {
            throw new IllegalArgumentException("delay.shouldFail must be a boolean");
        }
    }
    @Override public JobResult execute(JobContext context) throws InterruptedException {
        validate(context.parameters());
        long duration = context.parameters().path("durationMs").asLong();
        Thread.sleep(duration);
        if (context.parameters().path("shouldFail").asBoolean()) {
            throw new IllegalStateException("Delay handler failure requested");
        }
        return new JobResult("Waited " + duration + " ms");
    }
}
