package com.taskflow;

import com.fasterxml.jackson.databind.*;
import com.taskflow.dispatch.JobDispatcher;
import com.taskflow.execution.*;
import com.taskflow.job.*;
import com.taskflow.handler.*;
import com.taskflow.scheduling.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.*;
import org.springframework.context.annotation.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.*;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Testcontainers
@SpringBootTest(properties = "taskflow.scheduler.enabled=false")
@AutoConfigureMockMvc
class TaskFlowIT {
    @Container static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");
    @DynamicPropertySource static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }
    @TestConfiguration static class TimeConfig {
        @Bean @Primary Clock testClock() { return Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC); }
        @Bean GateHandler gateHandler() { return new GateHandler(); }
    }
    static class GateHandler implements JobHandler {
        volatile CountDownLatch entered = new CountDownLatch(2);
        volatile CountDownLatch release = new CountDownLatch(1);
        public String getName() { return "gate"; }
        public void validate(JsonNode parameters) {}
        public JobResult execute(JobContext context) throws Exception {
            entered.countDown();
            if (!release.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Gate timed out");
            return new JobResult("Released");
        }
    }
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JobRepository jobs;
    @Autowired ExecutionRepository executions;
    @Autowired ExecutionStore store;
    @Autowired ScheduleService scheduler;
    @Autowired JobDispatcher dispatcher;
    @Autowired StartupRecovery recovery;
    @Autowired Clock clock;
    @Autowired TransactionTemplate transactions;
    @Autowired GateHandler gate;

    @BeforeEach void clean() { executions.deleteAll(); jobs.deleteAll(); }

    @Test void servesDashboardAssetsAlongsideApi() throws Exception {
        mvc.perform(get("/index.html")).andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/html"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("/app.js")));
        mvc.perform(get("/app.js")).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("/api/v1/jobs")));
        mvc.perform(get("/app.css")).andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/css"));
    }

    @Test void describesHandlerParameters() throws Exception {
        var body = json.readTree(mvc.perform(get("/api/v1/handlers/details")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        Map<String, JsonNode> byName = new HashMap<>();
        body.forEach(handler -> byName.put(handler.path("name").asText(), handler));
        assertThat(byName).containsKeys("log", "delay", "healthCheck", "gate");
        assertThat(byName.get("log").at("/parameters/0/name").asText()).isEqualTo("message");
        assertThat(byName.get("healthCheck").at("/parameters/0/allowedValues/0").asText()).isEqualTo("self");
        assertThat(byName.get("gate").path("parameters").isEmpty()).isTrue();
    }

    @Test void createsRetrievesListsAndUpdatesSchedule() throws Exception {
        UUID id = create("log", "{\"message\":\"hello\"}", true);
        mvc.perform(get("/api/v1/jobs/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.nextRunAt").value("2026-01-01T00:00:10Z"));
        mvc.perform(get("/api/v1/jobs")).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(put("/api/v1/jobs/" + id).contentType("application/json")
                .content(body("log", "{\"message\":\"changed\"}", true).replace("*/10", "*/20")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.nextRunAt").value("2026-01-01T00:00:20Z"));
    }

    @Test void manuallyTriggersSuccessAndRetrievesHistoryEvenWhenDisabled() throws Exception {
        UUID job = create("log", "{\"message\":\"manual\"}", false);
        UUID execution = trigger(job);
        terminal(execution, ExecutionStatus.SUCCESS);
        mvc.perform(get("/api/v1/executions/" + execution)).andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("Message logged"))
                .andExpect(jsonPath("$.durationMs").value(0));
        mvc.perform(get("/api/v1/jobs/" + job + "/executions"))
                .andExpect(jsonPath("$.content[0].triggerType").value("MANUAL"));
    }

    @Test void persistsFailures() throws Exception {
        UUID id = trigger(create("delay", "{\"durationMs\":0,\"shouldFail\":true}", true));
        terminal(id, ExecutionStatus.FAILED);
        assertThat(executions.findById(id).orElseThrow().getErrorMessage()).contains("failure requested");
    }

    @Test void allowsOverlappingExecutionsWithoutBlockingApi() throws Exception {
        UUID job = create("gate", "{}", false);
        UUID first = null;
        UUID second = null;
        try {
            first = trigger(job);
            second = trigger(job);
            assertThat(gate.entered.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(executions.findById(first).orElseThrow().getStatus()).isEqualTo(ExecutionStatus.RUNNING);
            assertThat(executions.findById(second).orElseThrow().getStatus()).isEqualTo(ExecutionStatus.RUNNING);
        } finally {
            gate.release.countDown();
            if (first != null) terminal(first, ExecutionStatus.SUCCESS);
            if (second != null) terminal(second, ExecutionStatus.SUCCESS);
        }
    }

    @Test void pollAutomaticallyExecutesDueJobAndCoalescesMissedOccurrences() throws Exception {
        UUID id = create("log", "{\"message\":\"scheduled\"}", true);
        transactions.executeWithoutResult(tx -> jobs.findById(id).orElseThrow()
                .advance(clock.instant().minusSeconds(300), clock.instant()));
        poller().poll();
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            var history = executions.findByJobId(id, PageRequest.of(0, 10));
            assertThat(history.getTotalElements()).isEqualTo(1);
            assertThat(history.getContent().getFirst().getStatus()).isEqualTo(ExecutionStatus.SUCCESS);
        });
        assertThat(jobs.findById(id).orElseThrow().getNextRunAt()).isEqualTo(clock.instant().plusSeconds(10));
        poller().poll();
        assertThat(executions.count()).isEqualTo(1);
    }

    @Test void disablingPreventsSchedulingAndEnableRecalculates() throws Exception {
        UUID id = create("log", "{\"message\":\"disabled\"}", true);
        mvc.perform(post("/api/v1/jobs/" + id + "/disable")).andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));
        scheduler.schedule(id, clock.instant().plusSeconds(100));
        assertThat(executions.count()).isZero();
        mvc.perform(post("/api/v1/jobs/" + id + "/enable")).andExpect(status().isOk())
                .andExpect(jsonPath("$.nextRunAt").value("2026-01-01T00:00:10Z"));
    }

    @Test void redispatchesPersistedPendingAndPreservesParameterSnapshot() throws Exception {
        UUID jobId = create("log", "{\"message\":\"snapshot\"}", false);
        var pending = executions.save(new JobExecution(jobs.findById(jobId).orElseThrow(),
                TriggerType.MANUAL, clock.instant(), clock.instant()));
        mvc.perform(put("/api/v1/jobs/" + jobId).contentType("application/json")
                .content(body("delay", "{\"durationMs\":0,\"shouldFail\":true}", false)))
                .andExpect(status().isOk());
        poller().poll();
        terminal(pending.getId(), ExecutionStatus.SUCCESS);
        assertThat(executions.findById(pending.getId()).orElseThrow().getHandlerName()).isEqualTo("log");
    }

    @Test void exactlyOneConcurrentClaimWinsAndRecoveryDoesNotRetryRunning() throws Exception {
        UUID jobId = create("log", "{\"message\":\"claim\"}", false);
        var pending = executions.save(new JobExecution(jobs.findById(jobId).orElseThrow(),
                TriggerType.MANUAL, clock.instant(), clock.instant()));
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(8)) {
            List<Future<Boolean>> results = new ArrayList<>();
            for (int i = 0; i < 8; i++) results.add(pool.submit(() -> {
                start.await();
                return store.claim(pending.getId()).isPresent();
            }));
            start.countDown();
            int winners = 0;
            for (var result : results) if (result.get(10, TimeUnit.SECONDS)) winners++;
            assertThat(winners).isEqualTo(1);
        }
        assertThat(executions.findById(pending.getId()).orElseThrow().getStatus()).isEqualTo(ExecutionStatus.RUNNING);
        assertThat(store.recoverInterrupted()).isEqualTo(1);
        assertThat(store.claim(pending.getId())).isEmpty();
        var recovered = executions.findById(pending.getId()).orElseThrow();
        assertThat(recovered.getStatus()).isEqualTo(ExecutionStatus.FAILED);
        assertThat(recovered.getErrorMessage()).contains("Recovery:");
        assertThat(recovered.getFinishedAt()).isEqualTo(clock.instant());
    }

    @Test void scheduleAndExecutionInsertRollbackTogether() throws Exception {
        UUID id = create("log", "{\"message\":\"rollback\"}", true);
        var original = jobs.findById(id).orElseThrow().getNextRunAt();
        transactions.executeWithoutResult(tx -> {
            scheduler.schedule(id, clock.instant().plusSeconds(60));
            tx.setRollbackOnly();
        });
        assertThat(executions.count()).isZero();
        assertThat(jobs.findById(id).orElseThrow().getNextRunAt()).isEqualTo(original);
    }

    @Test void returnsConsistentValidationErrors() throws Exception {
        for (String request : List.of(body("missing", "{}", true),
                body("log", "{}", true), body("log", "{\"message\":\"ok\"}", true).replace("Europe/Berlin", "invalid"),
                body("log", "{\"message\":\"ok\"}", true).replace("*/10 * * * * *", "bad"),
                body("log", "{\"message\":\"ok\"}", true).replace("\"Demo\"", "\"\""))) {
            mvc.perform(post("/api/v1/jobs").contentType("application/json").content(request))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").exists());
        }
        mvc.perform(get("/api/v1/jobs?size=101")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/jobs/" + UUID.randomUUID())).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/jobs/not-a-uuid")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/handlers")).andExpect(jsonPath("$[0]").value("delay"));
        mvc.perform(get("/health")).andExpect(status().isOk());
    }

    private SchedulerPoller poller() {
        return new SchedulerPoller(jobs, executions, scheduler, dispatcher, recovery, clock, 100);
    }
    @Test void reportsExecutionStatistics() throws Exception {
        UUID job = create("delay", "{\"durationMs\":0,\"shouldFail\":false}", false);
        mvc.perform(get("/api/v1/jobs/" + job + "/stats")).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.successRatePercent").value(org.hamcrest.Matchers.nullValue()));
        terminal(trigger(job), ExecutionStatus.SUCCESS);
        terminal(trigger(job), ExecutionStatus.SUCCESS);
        mvc.perform(put("/api/v1/jobs/" + job).contentType("application/json")
                .content(body("delay", "{\"durationMs\":0,\"shouldFail\":true}", false))).andExpect(status().isOk());
        terminal(trigger(job), ExecutionStatus.FAILED);
        mvc.perform(get("/api/v1/jobs/" + job + "/stats")).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.succeeded").value(2))
                .andExpect(jsonPath("$.failed").value(1))
                .andExpect(jsonPath("$.successRatePercent").value(66.67))
                .andExpect(jsonPath("$.averageDurationMs").value(0.0))
                .andExpect(jsonPath("$.lastFailureAt").value("2026-01-01T00:00:00Z"));
        mvc.perform(get("/api/v1/jobs/" + UUID.randomUUID() + "/stats")).andExpect(status().isNotFound());
    }

    @Test void retentionDeletesOnlyOldFinishedExecutionsInBatches() throws Exception {
        UUID job = create("log", "{\"message\":\"old\"}", false);
        for (int i = 0; i < 3; i++) terminal(trigger(job), ExecutionStatus.SUCCESS);
        UUID pending = transactions.execute(tx -> executions.save(new JobExecution(jobs.findById(job).orElseThrow(),
                TriggerType.MANUAL, clock.instant(), clock.instant())).getId());
        assertThat(store.purgeFinishedBefore(clock.instant(), 10)).isZero();
        var later = Clock.offset(clock, Duration.ofDays(31));
        var retention = new HistoryRetention(store, new com.taskflow.config.RetentionProperties(30, 60_000, 2),
                recovery, later);
        assertThat(retention.purge()).isEqualTo(3);
        assertThat(executions.findAll()).extracting(JobExecution::getId).containsExactly(pending);
    }

    private UUID create(String handler, String parameters, boolean enabled) throws Exception {
        var result = mvc.perform(post("/api/v1/jobs").contentType("application/json")
                .content(body(handler, parameters, enabled))).andExpect(status().isCreated()).andReturn();
        return UUID.fromString(json.readTree(result.getResponse().getContentAsString()).path("id").asText());
    }
    private UUID trigger(UUID job) throws Exception {
        var result = mvc.perform(post("/api/v1/jobs/" + job + "/trigger"))
                .andExpect(status().isAccepted()).andReturn();
        return UUID.fromString(json.readTree(result.getResponse().getContentAsString()).path("id").asText());
    }
    private void terminal(UUID id, ExecutionStatus expected) {
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertThat(executions.findById(id).orElseThrow().getStatus()).isEqualTo(expected));
    }
    private String body(String handler, String parameters, boolean enabled) {
        return """
                {"name":"Demo","handlerName":"%s","cronExpression":"*/10 * * * * *",
                 "timezone":"Europe/Berlin","parameters":%s,"enabled":%s}
                """.formatted(handler, parameters, enabled);
    }
}
