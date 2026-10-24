package com.taskflow.dispatch;

import com.taskflow.execution.JobRunner;
import jakarta.annotation.PreDestroy;
import org.slf4j.*;
import org.springframework.stereotype.Component;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.*;

@Component
public class LocalJobDispatcher implements JobDispatcher {
    private static final Logger log = LoggerFactory.getLogger(LocalJobDispatcher.class);
    private final ThreadPoolExecutor pool;
    private final JobRunner runner;
    private final Set<UUID> submitted = ConcurrentHashMap.newKeySet();
    public LocalJobDispatcher(ThreadPoolExecutor pool, JobRunner runner) {
        this.pool = pool; this.runner = runner;
    }
    @PreDestroy
    public void stop() {
        pool.shutdown();
        try {
            if (!pool.awaitTermination(35, TimeUnit.SECONDS)) {
                pool.shutdownNow();
                pool.awaitTermination(5, TimeUnit.SECONDS);
            }
        } catch (InterruptedException e) {
            pool.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
    @Override public boolean dispatch(UUID id) {
        if (!submitted.add(id)) return true;
        try {
            pool.execute(() -> {
                try {
                    runner.run(id);
                } catch (Exception e) {
                    log.error("Execution infrastructure failure executionId={} exceptionType={}",
                            id, e.getClass().getSimpleName());
                } finally {
                    submitted.remove(id);
                }
            });
            return true;
        } catch (RejectedExecutionException e) {
            submitted.remove(id);
            log.debug("Executor full or stopping; execution remains PENDING executionId={}", id);
            return false;
        }
    }
}
