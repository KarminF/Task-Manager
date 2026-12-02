package com.taskflow.scheduling;

import com.taskflow.config.RetentionProperties;
import com.taskflow.execution.ExecutionStore;
import org.slf4j.*;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import java.time.Clock;
import java.time.Duration;

/** Periodically deletes SUCCESS and FAILED executions older than the configured retention period. */
@Component
public class HistoryRetention {
    private static final Logger log = LoggerFactory.getLogger(HistoryRetention.class);
    private final ExecutionStore store;
    private final RetentionProperties config;
    private final StartupRecovery recovery;
    private final Clock clock;
    public HistoryRetention(ExecutionStore store, RetentionProperties config, StartupRecovery recovery, Clock clock) {
        this.store = store; this.config = config; this.recovery = recovery; this.clock = clock;
    }
    @Scheduled(initialDelay = 30_000, fixedDelayString = "${taskflow.retention.cleanup-interval-ms:3600000}")
    public void cleanup() {
        if (!recovery.isReady()) return;
        try {
            purge();
        } catch (RuntimeException e) {
            log.warn("History retention failed; will retry exceptionType={}", e.getClass().getSimpleName());
        }
    }
    /** Deletes in short batches so a large backlog never holds one long transaction. */
    public int purge() {
        if (!config.enabled()) return 0;
        var cutoff = clock.instant().minus(Duration.ofDays(config.days()));
        int total = 0;
        int deleted;
        do {
            deleted = store.purgeFinishedBefore(cutoff, config.batchSize());
            total += deleted;
        } while (deleted == config.batchSize());
        if (total > 0) log.info("History retention removed executions={} cutoff={}", total, cutoff);
        return total;
    }
}
