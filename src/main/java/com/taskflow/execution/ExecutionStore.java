package com.taskflow.execution;

import com.taskflow.handler.JobContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Service
public class ExecutionStore {
    private final ExecutionRepository executions;
    private final Clock clock;
    public ExecutionStore(ExecutionRepository executions, Clock clock) {
        this.executions = executions; this.clock = clock;
    }
    @Transactional
    public Optional<ClaimedExecution> claim(UUID id) {
        if (executions.claim(id, clock.instant()) == 0) return Optional.empty();
        var e = executions.findById(id).orElseThrow();
        return Optional.of(new ClaimedExecution(e.getHandlerName(),
                new JobContext(e.getId(), e.getJobId(), e.getTriggerType(), e.getScheduledAt(), e.getParameters())));
    }
    @Transactional
    public void complete(UUID id, String result, String error) {
        executions.findById(id).orElseThrow().complete(result, error, clock.instant());
    }
    @Transactional
    public int recoverInterrupted() { return executions.recoverInterrupted(clock.instant()); }
    @Transactional
    public int purgeFinishedBefore(Instant cutoff, int limit) { return executions.deleteFinishedBefore(cutoff, limit); }
    public record ClaimedExecution(String handlerName, JobContext context) {}
}
