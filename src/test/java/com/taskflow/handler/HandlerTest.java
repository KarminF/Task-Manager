package com.taskflow.handler;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.taskflow.config.HealthProperties;
import com.taskflow.handler.builtin.*;
import org.junit.jupiter.api.Test;
import java.net.URI;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

class HandlerTest {
    private final ObjectMapper json = new ObjectMapper();
    @Test void discoversAndResolvesHandlers() {
        var log = new LogHandler();
        var registry = new HandlerRegistry(List.of(log, new DelayHandler()));
        assertThat(registry.names()).containsExactly("delay", "log");
        assertThat(registry.resolve("log")).isSameAs(log);
        assertThatThrownBy(() -> registry.resolve("shell")).hasMessageContaining("Unknown handler");
    }
    @Test void rejectsDuplicateNames() {
        assertThatThrownBy(() -> new HandlerRegistry(List.of(new LogHandler(), new LogHandler())))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("Duplicate");
    }
    @Test void validatesRequiredParametersAndBounds() throws Exception {
        assertThatThrownBy(() -> new LogHandler().validate(json.readTree("{}")))
                .hasMessageContaining("message");
        for (String invalid : List.of("-1", "30001", "1.2", "9999999999999999999999999999999999999", "\"10\"")) {
            var parameters = json.readTree("{\"durationMs\":" + invalid + ",\"shouldFail\":false}");
            assertThatThrownBy(() -> new DelayHandler().validate(parameters)).hasMessageContaining("durationMs");
        }
        assertThatThrownBy(() -> new DelayHandler().validate(json.readTree("{\"durationMs\":0}")))
                .hasMessageContaining("shouldFail");
    }
    @Test void rejectsUrlsAsHealthTargets() throws Exception {
        var handler = new HealthCheckHandler(new HealthProperties(100, 100,
                Map.of("self", URI.create("http://localhost:8080/health"))));
        handler.validate(json.readTree("{\"target\":\"self\"}"));
        assertThatThrownBy(() -> handler.validate(json.readTree("{\"target\":\"http://169.254.169.254/\"}")))
                .hasMessageContaining("allowlisted");
    }
    @Test void describesHandlersAndTheirParameters() {
        var health = new HealthCheckHandler(new HealthProperties(100, 100, Map.of(
                "self", URI.create("http://localhost:8080/health"), "api", URI.create("http://localhost:9000/health"))));
        var described = new HandlerRegistry(List.of(new LogHandler(), new DelayHandler(), health)).describe();
        assertThat(described).extracting(HandlerDescriptor::name).containsExactly("delay", "healthCheck", "log");
        var delay = described.getFirst();
        assertThat(delay.parameters()).extracting(ParameterSpec::name).containsExactly("durationMs", "shouldFail");
        assertThat(delay.parameters().getFirst().maximum()).isEqualTo(30_000);
        assertThat(delay.exampleParameters()).containsEntry("durationMs", 1000).containsEntry("shouldFail", false);
        assertThat(described.get(1).parameters().getFirst().allowedValues()).containsExactly("api", "self");
    }
    @Test void examplesPassTheirOwnValidation() {
        for (JobHandler handler : List.<JobHandler>of(new LogHandler(), new DelayHandler())) {
            handler.validate(json.valueToTree(HandlerDescriptor.of(handler).exampleParameters()));
        }
    }
}
