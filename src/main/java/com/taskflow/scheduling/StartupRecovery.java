package com.taskflow.scheduling;

import com.taskflow.execution.ExecutionStore;
import org.slf4j.*;
import org.springframework.boot.*;
import org.springframework.stereotype.Component;

@Component
public class StartupRecovery implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(StartupRecovery.class);
    private final ExecutionStore store;
    private volatile boolean ready;
    public StartupRecovery(ExecutionStore store) { this.store = store; }
    @Override public void run(ApplicationArguments args) {
        int recovered = store.recoverInterrupted();
        log.info("Startup recovery completed interruptedExecutions={}", recovered);
        ready = true;
    }
    public boolean isReady() { return ready; }
}
