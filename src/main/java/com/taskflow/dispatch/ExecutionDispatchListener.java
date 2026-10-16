package com.taskflow.dispatch;

import com.taskflow.execution.ExecutionCreated;
import org.slf4j.*;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.*;

@Component
public class ExecutionDispatchListener {
    private static final Logger log = LoggerFactory.getLogger(ExecutionDispatchListener.class);
    private final JobDispatcher dispatcher;
    public ExecutionDispatchListener(JobDispatcher dispatcher) { this.dispatcher = dispatcher; }
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void dispatch(ExecutionCreated event) {
        try {
            dispatcher.dispatch(event.executionId());
        } catch (RuntimeException e) {
            log.warn("Dispatch unavailable; execution remains persisted executionId={}", event.executionId());
        }
    }
}
