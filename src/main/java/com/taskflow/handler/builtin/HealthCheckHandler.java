package com.taskflow.handler.builtin;

import com.fasterxml.jackson.databind.JsonNode;
import com.taskflow.config.HealthProperties;
import com.taskflow.handler.*;
import org.springframework.stereotype.Component;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Component
public class HealthCheckHandler implements JobHandler {
    private final HttpClient client;
    private final Map<String, URI> targets;
    private final Duration requestTimeout;
    public HealthCheckHandler(HealthProperties config) {
        targets = Map.copyOf(config.targets());
        targets.forEach((name, uri) -> {
            if (name.isBlank() || !("http".equals(uri.getScheme()) || "https".equals(uri.getScheme()))
                    || uri.getHost() == null || uri.getUserInfo() != null || uri.getFragment() != null) {
                throw new IllegalArgumentException("Health target must be a named HTTP(S) endpoint without credentials or fragment");
            }
        });
        requestTimeout = Duration.ofMillis(config.requestTimeoutMs());
        client = HttpClient.newBuilder().connectTimeout(Duration.ofMillis(config.connectTimeoutMs()))
                .followRedirects(HttpClient.Redirect.NEVER).build();
    }
    @Override public String getName() { return "healthCheck"; }
    @Override public String getDescription() {
        return "Sends GET to an operator-configured endpoint; succeeds only on HTTP 2xx.";
    }
    @Override public List<ParameterSpec> getParameters() {
        return List.of(ParameterSpec.oneOf("target", "Name of a configured health target, not a URL.",
                targets.keySet().stream().sorted().toList()));
    }
    @Override public void validate(JsonNode p) {
        if (p == null || !p.path("target").isTextual() || !targets.containsKey(p.path("target").asText())) {
            throw new IllegalArgumentException("healthCheck.target must name a configured allowlisted target");
        }
    }
    @Override public JobResult execute(JobContext context) throws Exception {
        validate(context.parameters());
        String target = context.parameters().path("target").asText();
        var request = HttpRequest.newBuilder(targets.get(target)).timeout(requestTimeout).GET().build();
        long start = System.nanoTime();
        // Ignore the body; untrusted response content must not be retained in memory or persisted.
        var pending = client.sendAsync(request, HttpResponse.BodyHandlers.discarding());
        HttpResponse<Void> response;
        try {
            response = pending.get(requestTimeout.toMillis(), TimeUnit.MILLISECONDS);
        } finally {
            if (!pending.isDone()) pending.cancel(true);
        }
        long elapsed = Duration.ofNanos(System.nanoTime() - start).toMillis();
        String result = "HTTP " + response.statusCode() + " in " + elapsed + " ms";
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IllegalStateException("Health check failed: " + result);
        }
        return new JobResult(result);
    }
}
