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
}
