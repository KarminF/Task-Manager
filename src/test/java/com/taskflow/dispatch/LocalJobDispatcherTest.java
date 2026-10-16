package com.taskflow.dispatch;

import com.taskflow.execution.JobRunner;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class LocalJobDispatcherTest {
    @Test void saturationIsReportedAndDuplicateSubmissionDoesNotFillQueue() throws Exception {
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var runner = mock(JobRunner.class);
        doAnswer(invocation -> {
            entered.countDown();
            if (!release.await(5, TimeUnit.SECONDS)) throw new AssertionError("Test release timed out");
            return null;
        }).when(runner).run(any());
        var pool = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(1));
        try {
            var dispatcher = new LocalJobDispatcher(pool, runner);
            UUID first = UUID.randomUUID();
            assertThat(dispatcher.dispatch(first)).isTrue();
            assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(dispatcher.dispatch(first)).isTrue();
            assertThat(pool.getQueue()).isEmpty();
            assertThat(dispatcher.dispatch(UUID.randomUUID())).isTrue();
            assertThat(dispatcher.dispatch(UUID.randomUUID())).isFalse();
        } finally {
            release.countDown();
            pool.shutdown();
            assertThat(pool.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
        }
    }
}
