package com.taskflow.execution;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.taskflow.handler.*;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.*;

class JobRunnerTest {
    @Test void doesNotExecuteAnUnclaimedRecord() {
        var store = mock(ExecutionStore.class);
        var registry = mock(HandlerRegistry.class);
        UUID id = UUID.randomUUID();
        when(store.claim(id)).thenReturn(Optional.empty());
        new JobRunner(store, registry).run(id);
        verifyNoInteractions(registry);
        verify(store, never()).complete(any(), any(), any());
    }
    @Test void persistsHandlerFailure() throws Exception {
        var store = mock(ExecutionStore.class);
        var registry = mock(HandlerRegistry.class);
        var handler = mock(JobHandler.class);
        UUID id = UUID.randomUUID();
        var context = new JobContext(id, UUID.randomUUID(), TriggerType.MANUAL, Instant.EPOCH,
                JsonNodeFactory.instance.objectNode());
        when(store.claim(id)).thenReturn(Optional.of(new ExecutionStore.ClaimedExecution("test", context)));
        when(registry.resolve("test")).thenReturn(handler);
        when(handler.execute(context)).thenThrow(new IllegalStateException("expected failure"));
        new JobRunner(store, registry).run(id);
        verify(store).complete(id, null, "IllegalStateException: expected failure");
    }
    @Test void pendingExecutionCannotCompleteWithoutClaim() {
        var request = new com.taskflow.job.JobRequest("test", "log", "* * * * * *", "UTC",
                JsonNodeFactory.instance.objectNode().put("message", "hello"), true);
        var job = new com.taskflow.job.Job(request, Instant.EPOCH, Instant.EPOCH);
        var execution = new JobExecution(job, TriggerType.MANUAL, Instant.EPOCH, Instant.EPOCH);
        assertThat(execution.getStatus()).isEqualTo(ExecutionStatus.PENDING);
        assertThatThrownBy(() -> execution.complete("result", null, Instant.EPOCH))
                .isInstanceOf(IllegalStateException.class);
    }
}
