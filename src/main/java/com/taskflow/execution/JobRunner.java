package com.taskflow.execution;

import com.taskflow.handler.HandlerRegistry;
import org.slf4j.*;
import org.springframework.stereotype.Component;
import java.util.UUID;

@Component
public class JobRunner {
    private static final Logger log = LoggerFactory.getLogger(JobRunner.class);
    private final ExecutionStore store;
    private final HandlerRegistry handlers;
    public JobRunner(ExecutionStore store, HandlerRegistry handlers) {
        this.store = store; this.handlers = handlers;
    }
    public void run(UUID id) {
        var claimed = store.claim(id);
        if (claimed.isEmpty()) return;
        String result = null;
        String error = null;
        try {
            var task = claimed.get();
            var handler = handlers.resolve(task.handlerName());
            handler.validate(task.context().parameters());
            result = handler.execute(task.context()).result();
        } catch (Exception e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            error = e.getClass().getSimpleName() + ": " + (e.getMessage() == null ? "Handler failed" : e.getMessage());
            log.warn("Execution failed executionId={} exceptionType={}", id, e.getClass().getSimpleName());
        }
        store.complete(id, result, error);
        log.info("Execution completed executionId={} status={}", id, error == null ? "SUCCESS" : "FAILED");
    }
}
