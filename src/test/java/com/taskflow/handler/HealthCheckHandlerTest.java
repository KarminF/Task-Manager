package com.taskflow.handler;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.taskflow.config.HealthProperties;
import com.taskflow.execution.TriggerType;
import com.taskflow.handler.builtin.HealthCheckHandler;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import java.net.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;

class HealthCheckHandlerTest {
    private HttpServer server;
    private ExecutorService serverThreads;
    @BeforeEach void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        serverThreads = Executors.newCachedThreadPool();
        server.setExecutor(serverThreads);
        server.start();
    }
    @AfterEach void stop() {
        server.stop(0);
        serverThreads.shutdownNow();
    }
    @Test void returnsStatusAndTimingAndRejectsUnsuccessfulResponses() throws Exception {
        server.createContext("/ok", exchange -> { exchange.sendResponseHeaders(204, -1); exchange.close(); });
        server.createContext("/fail", exchange -> { exchange.sendResponseHeaders(503, -1); exchange.close(); });
        assertThat(handler("/ok", 2000).execute(context()).result()).contains("HTTP 204", "ms");
        assertThatThrownBy(() -> handler("/fail", 2000).execute(context())).hasMessageContaining("HTTP 503");
    }
    @Test void doesNotFollowRedirects() {
        server.createContext("/redirect", exchange -> {
            exchange.getResponseHeaders().add("Location", "http://127.0.0.1:1/private");
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });
        assertThatThrownBy(() -> handler("/redirect", 2000).execute(context())).hasMessageContaining("HTTP 302");
    }
    @Test void timesOutWhileReadingResponseBody() {
        var release = new CountDownLatch(1);
        server.createContext("/slow", exchange -> {
            try {
                exchange.sendResponseHeaders(200, 100);
                exchange.getResponseBody().write(1);
                exchange.getResponseBody().flush();
                release.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                exchange.close();
            }
        });
        try {
            assertThatThrownBy(() -> handler("/slow", 200).execute(context())).isInstanceOf(Exception.class);
        } finally {
            release.countDown();
        }
    }
    private HealthCheckHandler handler(String path, int timeout) {
        return new HealthCheckHandler(new HealthProperties(1000, timeout, Map.of("test",
                URI.create("http://127.0.0.1:" + server.getAddress().getPort() + path))));
    }
    private JobContext context() {
        return new JobContext(UUID.randomUUID(), UUID.randomUUID(), TriggerType.MANUAL, Instant.EPOCH,
                JsonNodeFactory.instance.objectNode().put("target", "test"));
    }
}
